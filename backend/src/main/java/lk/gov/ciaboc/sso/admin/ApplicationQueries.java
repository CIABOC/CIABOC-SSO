package lk.gov.ciaboc.sso.admin;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.gov.ciaboc.sso.access.AccessReader;
import lk.gov.ciaboc.sso.application.AppPermission;
import lk.gov.ciaboc.sso.application.AppPermissionRepository;
import lk.gov.ciaboc.sso.application.AppRole;
import lk.gov.ciaboc.sso.application.AppRoleRepository;
import lk.gov.ciaboc.sso.application.ApplicationRepository;
import lk.gov.ciaboc.sso.application.ClientType;
import lk.gov.ciaboc.sso.application.ConnectedApplication;
import lk.gov.ciaboc.sso.config.SsoProperties;
import lk.gov.ciaboc.sso.web.Problem;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Reads applications with their roles, permissions and people. */
@Component
class ApplicationQueries {

    record PermissionView(UUID id, String code, String name, String description) {
    }

    record RoleView(UUID id, String code, String name, String description, boolean systemRole, Set<UUID> permissionIds, int people) {
    }

    /** What the account form needs: every application with the roles and permissions that can be given. */
    record CatalogEntry(UUID id, String clientId, String name, String description, String icon, boolean enabled, boolean builtIn,
            List<RoleView> roles, List<PermissionView> permissions) {
    }

    record ApplicationSummary(UUID id, String clientId, String name, String description, String icon, boolean enabled,
            boolean builtIn, int people, int roles, boolean signOutFailing) {
    }

    /** @param signOutError why the application could not be told about a sign-out, when the last attempt failed */
    record ApplicationDetails(CatalogEntry application, ClientType clientType, String issuer, String launchUrl,
            List<String> redirectUris, List<String> signOutUris, String backchannelLogoutUrl,
            Instant signOutDeliveredAt, Instant signOutFailedAt, String signOutError) {
    }

    record PersonView(UUID accountId, String fullName, String username, boolean enabled, String roleName, Instant lastOpenedAt) {
    }

    private static final String SIGN_OUT_FAILING = "a.backchannel_error_at IS NOT NULL"
            + " AND a.backchannel_error_at > COALESCE(a.backchannel_ok_at, '-infinity')";

    private final ApplicationRepository applications;
    private final AppRoleRepository roles;
    private final AppPermissionRepository permissions;
    private final JdbcClient jdbc;
    private final SsoProperties properties;

    ApplicationQueries(ApplicationRepository applications, AppRoleRepository roles, AppPermissionRepository permissions,
            JdbcClient jdbc, SsoProperties properties) {
        this.applications = applications;
        this.roles = roles;
        this.permissions = permissions;
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    List<CatalogEntry> catalog() {
        return jdbc.sql("SELECT id FROM application ORDER BY built_in DESC, lower(name)").query(UUID.class).list()
                .stream().map(id -> entry(applications.findById(id).orElseThrow())).toList();
    }

    List<ApplicationSummary> list() {
        return jdbc.sql("SELECT a.*, (" + SIGN_OUT_FAILING + """
                        ) AS failing,
                               (SELECT count(*) FROM access_grant g WHERE g.application_id = a.id) AS people,
                               (SELECT count(*) FROM app_role r WHERE r.application_id = a.id) AS roles
                        FROM application a ORDER BY a.built_in DESC, lower(a.name)
                        """)
                .query((row, n) -> new ApplicationSummary(row.getObject("id", UUID.class), row.getString("client_id"),
                        row.getString("name"), row.getString("description"), row.getString("icon"), row.getBoolean("enabled"),
                        row.getBoolean("built_in"), row.getInt("people"), row.getInt("roles"), row.getBoolean("failing")))
                .list();
    }

    @Transactional(readOnly = true)
    ApplicationDetails one(UUID id) {
        ConnectedApplication application = applications.findById(id)
                .orElseThrow(() -> Problem.notFound("This application does not exist."));
        CatalogEntry entry = entry(application);
        return jdbc.sql("SELECT a.backchannel_ok_at, a.backchannel_error_at, a.backchannel_error, (" + SIGN_OUT_FAILING
                        + ") AS failing FROM application a WHERE a.id = :id")
                .param("id", id)
                .query((row, n) -> new ApplicationDetails(entry, application.getClientType(), properties.url(),
                        application.getLaunchUrl(), List.copyOf(application.getRedirectUris()),
                        List.copyOf(application.getSignOutUris()), application.getBackchannelLogoutUrl(),
                        Times.read(row, "backchannel_ok_at"), Times.read(row, "backchannel_error_at"),
                        row.getBoolean("failing") ? row.getString("backchannel_error") : null))
                .single();
    }

    List<PersonView> people(UUID applicationId) {
        return jdbc.sql("""
                        SELECT p.id, p.full_name, p.username, p.enabled, r.name AS role_name,
                        """ + AccessReader.LAST_OPENED + """
                         AS last_opened_at
                        FROM access_grant g
                        JOIN account p ON p.id = g.account_id
                        JOIN app_role r ON r.id = g.role_id
                        WHERE g.application_id = :id
                        ORDER BY lower(p.full_name)
                        """)
                .param("id", applicationId)
                .query((row, n) -> new PersonView(row.getObject("id", UUID.class), row.getString("full_name"),
                        row.getString("username"), row.getBoolean("enabled"), row.getString("role_name"),
                        Times.read(row, "last_opened_at")))
                .list();
    }

    private CatalogEntry entry(ConnectedApplication application) {
        UUID id = application.getId();
        Map<UUID, Integer> people = jdbc.sql("SELECT role_id, count(*) AS people FROM access_grant WHERE application_id = :id GROUP BY role_id")
                .param("id", id)
                .query((row, n) -> Map.entry(row.getObject("role_id", UUID.class), row.getInt("people")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        List<RoleView> roleViews = roles.findByApplicationIdOrderBySortOrderAscNameAsc(id).stream()
                .map(role -> view(role, people.getOrDefault(role.getId(), 0))).toList();
        List<PermissionView> permissionViews = permissions.findByApplicationIdOrderBySortOrderAscNameAsc(id).stream()
                .map(p -> new PermissionView(p.getId(), p.getCode(), p.getName(), p.getDescription())).toList();
        return new CatalogEntry(id, application.getClientId(), application.getName(), application.getDescription(),
                application.getIcon(), application.isEnabled(), application.isBuiltIn(), roleViews, permissionViews);
    }

    private static RoleView view(AppRole role, int people) {
        return new RoleView(role.getId(), role.getCode(), role.getName(), role.getDescription(), role.isSystemRole(),
                role.getPermissions().stream().map(AppPermission::getId).collect(Collectors.toSet()), people);
    }
}
