package lk.gov.ciaboc.sso.access;

import java.sql.Array;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Answers the question asked at every sign-in: may this person open this application, and what may they do there? */
@Component
public class AccessReader {

    /** Codes of everything a grant allows: the role's permissions plus the extra ones. Expects "access_grant g". */
    public static final String PERMISSION_CODES = """
            ARRAY(SELECT p.code FROM app_permission p
                  WHERE p.id IN (SELECT rp.permission_id FROM app_role_permission rp WHERE rp.role_id = g.role_id
                                 UNION
                                 SELECT gp.permission_id FROM access_grant_permission gp WHERE gp.grant_id = g.id)
                  ORDER BY p.sort_order, p.code)""";

    /** When the person last opened the application, also long after they signed out of it. Expects "access_grant g". */
    public static final String LAST_OPENED = """
            (SELECT max(e.occurred_at) FROM audit_event e
             WHERE e.account_id = g.account_id AND e.application_id = g.application_id AND e.action = 'APPLICATION_SIGN_IN')""";

    private final JdbcClient jdbc;

    AccessReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Access(UUID applicationId, String applicationName, String roleCode, String roleName, List<String> permissions) {
    }

    /** Empty when the account is switched off, the application is switched off, or access was never given. */
    public Optional<Access> find(UUID accountId, String clientId) {
        return jdbc.sql("SELECT a.id, a.name, r.code AS role_code, r.name AS role_name, " + PERMISSION_CODES + """
                         AS permissions
                        FROM access_grant g
                        JOIN account person ON person.id = g.account_id AND person.enabled
                        JOIN application a  ON a.id = g.application_id AND a.enabled
                        JOIN app_role r     ON r.id = g.role_id
                        WHERE g.account_id = :account AND a.client_id = :client
                        """)
                .param("account", accountId)
                .param("client", clientId)
                .query((row, n) -> new Access(row.getObject("id", UUID.class), row.getString("name"),
                        row.getString("role_code"), row.getString("role_name"), strings(row.getArray("permissions"))))
                .optional();
    }

    public static List<String> strings(Array array) throws SQLException {
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }
}
