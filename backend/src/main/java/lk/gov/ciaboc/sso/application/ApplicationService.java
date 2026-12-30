package lk.gov.ciaboc.sso.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.gov.ciaboc.sso.access.AccessService;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SsoPermission;
import lk.gov.ciaboc.sso.signout.SignOutService;
import lk.gov.ciaboc.sso.web.Problem;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Connecting applications and defining the roles and permissions inside each of them. */
@Service
public class ApplicationService {

    private final ApplicationRepository applications;
    private final AppRoleRepository roles;
    private final AppPermissionRepository permissions;
    private final AccessService access;
    private final SignOutService signOut;
    private final AuditService audit;
    private final PasswordEncoder encoder;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    ApplicationService(ApplicationRepository applications, AppRoleRepository roles, AppPermissionRepository permissions,
            AccessService access, SignOutService signOut, AuditService audit, PasswordEncoder encoder, JdbcClient jdbc,
            Clock clock) {
        this.applications = applications;
        this.roles = roles;
        this.permissions = permissions;
        this.access = access;
        this.signOut = signOut;
        this.audit = audit;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** @param clientSecret shown once; null for applications that cannot keep a secret */
    public record NewApplication(UUID id, String clientSecret) {
    }

    // ------------------------------------------------------------------ applications

    @Transactional
    public NewApplication create(ApplicationForm form, CurrentAccount by) {
        requireManageApplications(by);
        form.checkAddresses();
        if (applications.findByClientId(form.clientId()).isPresent()) {
            throw Problem.field("clientId", "Another application already uses this client ID");
        }
        ConnectedApplication application = new ConnectedApplication(form.clientId(), form.clientType(), clock.instant());
        apply(form, application);
        String secret = form.clientType() == ClientType.WEB ? newSecret(application) : null;
        applications.save(application);
        // Access is always given through a role, so there is one to start with.
        AppRole user = new AppRole(application, "USER", 10);
        user.define("User", "Can sign in", List.of());
        roles.save(user);
        write(AuditAction.APPLICATION_CREATED, application, "Client ID " + application.getClientId());
        return new NewApplication(application.getId(), secret);
    }

    @Transactional
    public void update(UUID id, ApplicationForm form, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(id);
        form.checkAddresses();
        apply(form, application);
        write(AuditAction.APPLICATION_CHANGED, application, "Sign-in addresses: " + String.join(", ", form.redirectUris()));
    }

    private void apply(ApplicationForm form, ConnectedApplication application) {
        application.describe(form.name(), form.description(), form.icon(), clock.instant());
        application.connect(form.launchUrl(), form.redirectUris(), form.signOutUris(), form.backchannelLogoutUrl(), clock.instant());
    }

    @Transactional
    public void setEnabled(UUID id, boolean enabled, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(id);
        if (application.isEnabled() == enabled) {
            return;
        }
        application.setEnabled(enabled, clock.instant());
        if (!enabled) {
            signOut.everyoneFrom(id);
        }
        write(enabled ? AuditAction.APPLICATION_ENABLED : AuditAction.APPLICATION_DISABLED, application, null);
    }

    /** @return the new secret; the old one stops working at once */
    @Transactional
    public String changeSecret(UUID id, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(id);
        if (application.getClientType() != ClientType.WEB) {
            throw Problem.conflict("This kind of application has no client secret.");
        }
        String secret = newSecret(application);
        write(AuditAction.CLIENT_SECRET_CHANGED, application, null);
        return secret;
    }

    @Transactional
    public void delete(UUID id, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(id);
        int people = count("SELECT count(*) FROM access_grant WHERE application_id = :id", id);
        if (people > 0) {
            throw Problem.conflict(people(people) + " still access to this application. Remove their access first, or switch the application off.");
        }
        roles.deleteAll(roles.findByApplicationIdOrderBySortOrderAscNameAsc(id));
        roles.flush();
        applications.delete(application);
        write(AuditAction.APPLICATION_DELETED, application, "Client ID " + application.getClientId());
    }

    private String newSecret(ConnectedApplication application) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        application.setClientSecretHash(encoder.encode(secret), clock.instant());
        return secret;
    }

    // ------------------------------------------------------------------ permissions

    @Transactional
    public UUID createPermission(UUID applicationId, PermissionForm form, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(applicationId);
        List<AppPermission> existing = permissions.findByApplicationIdOrderBySortOrderAscNameAsc(applicationId);
        if (existing.stream().anyMatch(permission -> permission.getCode().equals(form.code()))) {
            throw Problem.field("code", "This permission code already exists");
        }
        int last = existing.isEmpty() ? 0 : existing.getLast().getSortOrder();
        AppPermission permission = permissions.save(
                new AppPermission(application, form.code(), form.name(), form.description(), last + 10));
        write(AuditAction.PERMISSION_CREATED, application, form.name() + " (" + form.code() + ")");
        return permission.getId();
    }

    @Transactional
    public void updatePermission(UUID applicationId, UUID permissionId, PermissionForm form, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(applicationId);
        AppPermission permission = permission(applicationId, permissionId);
        permission.describe(form.name(), form.description());
        write(AuditAction.PERMISSION_CHANGED, application, form.name() + " (" + permission.getCode() + ")");
    }

    @Transactional
    public void deletePermission(UUID applicationId, UUID permissionId, CurrentAccount by) {
        requireManageApplications(by);
        ConnectedApplication application = connected(applicationId);
        AppPermission permission = permission(applicationId, permissionId);
        List<String> users = jdbc.sql("""
                        SELECT r.name FROM app_role r JOIN app_role_permission rp ON rp.role_id = r.id
                        WHERE rp.permission_id = :id ORDER BY r.name""").param("id", permissionId).query(String.class).list();
        if (!users.isEmpty()) {
            throw Problem.conflict("This permission is part of: " + String.join(", ", users) + ". Remove it from there first.");
        }
        int people = count("SELECT count(*) FROM access_grant_permission WHERE permission_id = :id", permissionId);
        if (people > 0) {
            throw Problem.conflict(people(people) + " this permission as an extra. Remove it from their accounts first.");
        }
        permissions.delete(permission);
        write(AuditAction.PERMISSION_DELETED, application, permission.getName() + " (" + permission.getCode() + ")");
    }

    // ------------------------------------------------------------------ roles

    @Transactional
    public UUID createRole(UUID applicationId, RoleForm form, CurrentAccount by) {
        ConnectedApplication application = application(applicationId);
        requireMayDefineRoles(application, by);
        List<AppRole> existing = roles.findByApplicationIdOrderBySortOrderAscNameAsc(applicationId);
        if (existing.stream().anyMatch(role -> role.getCode().equals(form.code()))) {
            throw Problem.field("code", "This role code already exists");
        }
        AppRole role = new AppRole(application, form.code(), existing.isEmpty() ? 10 : existing.getLast().getSortOrder() + 10);
        Set<AppPermission> chosen = chosen(applicationId, form);
        role.define(form.name(), form.description(), chosen);
        roles.save(role);
        write(AuditAction.ROLE_CREATED, application, form.name() + ": " + names(chosen));
        return role.getId();
    }

    /** People who hold the role are signed out of the application, so the change applies to them at once. */
    @Transactional
    public void updateRole(UUID applicationId, UUID roleId, RoleForm form, CurrentAccount by) {
        access.lockAdministrators();
        ConnectedApplication application = application(applicationId);
        requireMayDefineRoles(application, by);
        AppRole role = role(applicationId, roleId);
        Set<AppPermission> before = new HashSet<>(role.getPermissions());
        Set<AppPermission> chosen = chosen(applicationId, form);
        role.define(form.name(), form.description(), chosen);
        roles.flush();
        access.requireAnAdministrator();
        if (!before.equals(chosen)) {
            signOut.everyoneWithRole(roleId);
        }
        write(AuditAction.ROLE_CHANGED, application, form.name() + ": " + names(chosen));
    }

    @Transactional
    public void deleteRole(UUID applicationId, UUID roleId, CurrentAccount by) {
        ConnectedApplication application = application(applicationId);
        requireMayDefineRoles(application, by);
        AppRole role = role(applicationId, roleId);
        int people = count("SELECT count(*) FROM access_grant WHERE role_id = :id", roleId);
        if (people > 0) {
            throw Problem.conflict(people(people) + " this role. Give them another role first.");
        }
        roles.delete(role);
        write(AuditAction.ROLE_DELETED, application, role.getName());
    }

    private Set<AppPermission> chosen(UUID applicationId, RoleForm form) {
        Set<AppPermission> own = new HashSet<>(permissions.findByApplicationIdOrderBySortOrderAscNameAsc(applicationId));
        own.removeIf(permission -> !form.permissionIds().contains(permission.getId()));
        return own;
    }

    // ------------------------------------------------------------------ helpers

    private static void requireManageApplications(CurrentAccount by) {
        if (!by.may(SsoPermission.MANAGE_APPLICATIONS)) {
            throw Problem.forbidden("You do not have permission to change applications.");
        }
    }

    /** The SSO's own roles decide who controls everything else, so they need the highest permission. */
    private static void requireMayDefineRoles(ConnectedApplication application, CurrentAccount by) {
        if (!application.isBuiltIn()) {
            requireManageApplications(by);
        } else if (!by.may(SsoPermission.MANAGE_ADMINISTRATORS)) {
            throw Problem.forbidden("Only an administrator can change the roles of the SSO itself.");
        }
    }

    private ConnectedApplication application(UUID id) {
        return applications.findById(id).orElseThrow(() -> Problem.notFound("This application does not exist."));
    }

    private ConnectedApplication connected(UUID id) {
        ConnectedApplication application = application(id);
        if (application.isBuiltIn()) {
            throw Problem.conflict("The SSO itself cannot be changed here.");
        }
        return application;
    }

    private AppRole role(UUID applicationId, UUID roleId) {
        AppRole role = roles.findById(roleId).filter(found -> found.getApplication().getId().equals(applicationId))
                .orElseThrow(() -> Problem.notFound("This role does not exist."));
        if (role.isSystemRole()) {
            throw Problem.conflict("The role \"" + role.getName() + "\" is fixed and cannot be changed.");
        }
        return role;
    }

    private AppPermission permission(UUID applicationId, UUID permissionId) {
        return permissions.findById(permissionId).filter(found -> found.getApplication().getId().equals(applicationId))
                .orElseThrow(() -> Problem.notFound("This permission does not exist."));
    }

    private int count(String sql, UUID id) {
        return jdbc.sql(sql).param("id", id).query(Integer.class).single();
    }

    private static String people(int count) {
        return count == 1 ? "1 person has" : count + " people have";
    }

    private static String names(Set<AppPermission> permissions) {
        return permissions.isEmpty() ? "no permissions"
                : permissions.stream().map(AppPermission::getName).sorted().collect(Collectors.joining(", "));
    }

    private void write(AuditAction action, ConnectedApplication application, String detail) {
        audit.entry(action).in(application.getId(), application.getName()).detail(detail).write();
    }
}
