package lk.gov.ciaboc.sso.access;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.application.AppPermission;
import lk.gov.ciaboc.sso.application.AppPermissionRepository;
import lk.gov.ciaboc.sso.application.AppRole;
import lk.gov.ciaboc.sso.application.AppRoleRepository;
import lk.gov.ciaboc.sso.application.ConnectedApplication;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SsoPermission;
import lk.gov.ciaboc.sso.signout.SignOutService;
import lk.gov.ciaboc.sso.web.Problem;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Decides who may open which application, and protects the administrators of the SSO itself. */
@Service
public class AccessService {

    private final AccessGrantRepository grants;
    private final AppRoleRepository roles;
    private final AppPermissionRepository permissions;
    private final SignOutService signOut;
    private final JdbcClient jdbc;
    private final Clock clock;

    AccessService(AccessGrantRepository grants, AppRoleRepository roles, AppPermissionRepository permissions,
            SignOutService signOut, JdbcClient jdbc, Clock clock) {
        this.grants = grants;
        this.roles = roles;
        this.permissions = permissions;
        this.signOut = signOut;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Makes the account's access exactly what was asked for. Where access to an application changed, the person is
     * signed out of it, so that the next request there already uses the new role.
     *
     * @return what changed, in words, for the activity log
     */
    @Transactional
    public List<String> replace(Account account, List<AccessRequest> wanted, CurrentAccount by) {
        Instant now = clock.instant();
        Map<UUID, AccessGrant> existing = new LinkedHashMap<>();
        grants.findByAccountId(account.getId()).forEach(grant -> existing.put(grant.getApplication().getId(), grant));
        Set<UUID> seen = new HashSet<>();
        List<String> changes = new ArrayList<>();

        for (AccessRequest request : wanted) {
            if (!seen.add(request.applicationId())) {
                throw Problem.of(HttpStatus.BAD_REQUEST, "An application can be chosen only once.");
            }
            AppRole role = roles.findById(request.roleId())
                    .filter(found -> found.getApplication().getId().equals(request.applicationId()))
                    .orElseThrow(() -> Problem.of(HttpStatus.BAD_REQUEST, "Choose a role for each application."));
            ConnectedApplication application = role.getApplication();
            Set<AppPermission> extra = extraPermissions(request, role);

            AccessGrant grant = existing.remove(application.getId());
            if (grant == null) {
                requireRight(application, account, by);
                grants.save(new AccessGrant(account, role, extra, now));
                changes.add(application.getName() + ": " + describe(role, extra));
            } else if (!grant.getRole().getId().equals(role.getId()) || !ids(grant.getExtraPermissions()).equals(ids(extra))) {
                requireRight(application, account, by);
                String before = describe(grant.getRole(), grant.getExtraPermissions());
                grant.change(role, extra, now);
                signOut.accountFrom(account.getId(), application.getId());
                changes.add(application.getName() + ": " + before + " → " + describe(role, extra));
            }
        }
        for (AccessGrant removed : existing.values()) {
            ConnectedApplication application = removed.getApplication();
            requireRight(application, account, by);
            grants.delete(removed);
            signOut.accountFrom(account.getId(), application.getId());
            changes.add(application.getName() + ": access removed (was " + removed.getRole().getName() + ")");
        }
        grants.flush();
        return changes;
    }

    private Set<AppPermission> extraPermissions(AccessRequest request, AppRole role) {
        Set<AppPermission> extra = new HashSet<>();
        for (AppPermission permission : permissions.findAllById(request.extraPermissionIds())) {
            if (!permission.getApplication().getId().equals(request.applicationId())) {
                throw Problem.of(HttpStatus.BAD_REQUEST, "A permission belongs to another application.");
            }
            if (role.getPermissions().stream().noneMatch(own -> own.getId().equals(permission.getId()))) {
                extra.add(permission);
            }
        }
        return extra;
    }

    private void requireRight(ConnectedApplication application, Account account, CurrentAccount by) {
        if (!application.isBuiltIn()) {
            return;
        }
        if (!by.may(SsoPermission.MANAGE_ADMINISTRATORS)) {
            throw Problem.forbidden("Only an administrator can give or change access to the SSO itself.");
        }
        if (account.getId().equals(by.id())) {
            throw Problem.forbidden("You cannot change your own access to the SSO. Ask another administrator.");
        }
    }

    /** People who manage the SSO may only be changed by an administrator; otherwise a password reset would be a way in. */
    public void requireMayChange(Account account, CurrentAccount by) {
        boolean managesSso = grants.findByAccountId(account.getId()).stream().anyMatch(grant -> grant.getApplication().isBuiltIn());
        if (managesSso && !by.may(SsoPermission.MANAGE_ADMINISTRATORS)) {
            throw Problem.forbidden("This person has access to the SSO itself. Only an administrator can change this account.");
        }
    }

    /**
     * Call before a change that could take away the last administrator, and {@link #requireAnAdministrator} after it.
     * The lock makes two such changes wait for each other, so two administrators cannot remove one another.
     */
    @Transactional
    public void lockAdministrators() {
        jdbc.sql("SELECT id FROM application WHERE client_id = 'sso' FOR UPDATE").query(UUID.class).single();
    }

    @Transactional
    public void requireAnAdministrator() {
        grants.flush();
        boolean found = jdbc.sql("SELECT EXISTS (SELECT 1 FROM access_grant g"
                        + " JOIN application a ON a.id = g.application_id AND a.client_id = 'sso'"
                        + " JOIN account person ON person.id = g.account_id AND person.enabled"
                        + " WHERE :permission = ANY (" + AccessReader.PERMISSION_CODES + "))")
                .param("permission", SsoPermission.MANAGE_ADMINISTRATORS)
                .query(Boolean.class).single();
        if (!found) {
            throw Problem.conflict("At least one active administrator must remain.");
        }
    }

    private static String describe(AppRole role, Set<AppPermission> extra) {
        if (extra.isEmpty()) {
            return role.getName();
        }
        return role.getName() + " + " + extra.stream()
                .sorted(Comparator.comparingInt(AppPermission::getSortOrder))
                .map(AppPermission::getName).collect(Collectors.joining(", "));
    }

    private static Set<UUID> ids(Set<AppPermission> permissions) {
        return permissions.stream().map(AppPermission::getId).collect(Collectors.toSet());
    }
}
