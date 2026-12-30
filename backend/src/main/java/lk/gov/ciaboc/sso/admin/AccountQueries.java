package lk.gov.ciaboc.sso.admin;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.gov.ciaboc.sso.web.Problem;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads accounts together with what each person can open. */
@Component
class AccountQueries {

    enum Status { ALL, ACTIVE, DISABLED, LOCKED, NEVER_SIGNED_IN }

    record AccessView(UUID applicationId, String clientId, String applicationName, String icon, UUID roleId, String roleName,
            List<UUID> extraPermissionIds) {
    }

    record AccountView(UUID id, String username, String fullName, String email, boolean enabled, boolean locked,
            boolean mustChangePassword, Instant lastSignInAt, Instant createdAt, List<AccessView> access) {
    }

    record AccountPage(List<AccountView> accounts, int total) {
    }

    private final JdbcClient jdbc;
    private final Clock clock;

    AccountQueries(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    AccountPage page(String search, Status status, UUID applicationId, int page, int size) {
        String where = " WHERE (a.username ILIKE :like OR a.full_name ILIKE :like OR COALESCE(a.email, '') ILIKE :like)"
                + switch (status) {
                    case ALL -> "";
                    case ACTIVE -> " AND a.enabled";
                    case DISABLED -> " AND NOT a.enabled";
                    case LOCKED -> " AND a.locked_until > :now";
                    case NEVER_SIGNED_IN -> " AND a.enabled AND a.last_sign_in_at IS NULL";
                }
                + (applicationId == null ? ""
                        : " AND EXISTS (SELECT 1 FROM access_grant g WHERE g.account_id = a.id AND g.application_id = :application)");
        Map<String, Object> params = new HashMap<>(Map.of("like", like(search), "now", Times.param(clock.instant())));
        if (applicationId != null) {
            params.put("application", applicationId);
        }
        int total = jdbc.sql("SELECT count(*) FROM account a" + where).params(params).query(Integer.class).single();
        List<AccountView> rows = jdbc.sql("SELECT a.* FROM account a" + where
                        + " ORDER BY lower(a.full_name), a.id LIMIT :size OFFSET :offset")
                .params(params).param("size", size).param("offset", page * size)
                .query((row, n) -> account(row)).list();
        return new AccountPage(withAccess(rows), total);
    }

    AccountView one(UUID id) {
        AccountView account = jdbc.sql("SELECT a.* FROM account a WHERE a.id = :id").param("id", id)
                .query((row, n) -> account(row)).optional()
                .orElseThrow(() -> Problem.notFound("This account does not exist."));
        return withAccess(List.of(account)).getFirst();
    }

    private List<AccountView> withAccess(List<AccountView> accounts) {
        if (accounts.isEmpty()) {
            return accounts;
        }
        record Row(UUID accountId, AccessView access) {
        }
        Map<UUID, List<AccessView>> byAccount = jdbc.sql("""
                        SELECT g.account_id, a.id AS application_id, a.client_id, a.name, a.icon, r.id AS role_id, r.name AS role_name,
                               ARRAY(SELECT gp.permission_id FROM access_grant_permission gp WHERE gp.grant_id = g.id) AS extra
                        FROM access_grant g
                        JOIN application a ON a.id = g.application_id
                        JOIN app_role r ON r.id = g.role_id
                        WHERE g.account_id IN (:ids)
                        ORDER BY a.built_in DESC, lower(a.name)
                        """)
                .param("ids", accounts.stream().map(AccountView::id).toList())
                .query((row, n) -> new Row(row.getObject("account_id", UUID.class),
                        new AccessView(row.getObject("application_id", UUID.class), row.getString("client_id"),
                                row.getString("name"), row.getString("icon"), row.getObject("role_id", UUID.class),
                                row.getString("role_name"), Arrays.asList((UUID[]) row.getArray("extra").getArray()))))
                .list().stream()
                .collect(Collectors.groupingBy(Row::accountId, Collectors.mapping(Row::access, Collectors.toList())));
        return accounts.stream().map(a -> new AccountView(a.id(), a.username(), a.fullName(), a.email(), a.enabled(), a.locked(),
                a.mustChangePassword(), a.lastSignInAt(), a.createdAt(), byAccount.getOrDefault(a.id(), List.of()))).toList();
    }

    private AccountView account(ResultSet row) throws SQLException {
        Instant lockedUntil = Times.read(row, "locked_until");
        return new AccountView(row.getObject("id", UUID.class), row.getString("username"), row.getString("full_name"),
                row.getString("email"), row.getBoolean("enabled"), lockedUntil != null && lockedUntil.isAfter(clock.instant()),
                row.getBoolean("must_change_password"), Times.read(row, "last_sign_in_at"), Times.read(row, "created_at"), List.of());
    }

    /** Text typed into a search box: "%" and "_" are searched for as they are, not used as wildcards. */
    static String like(String search) {
        String text = search == null ? "" : search.strip();
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
