package lk.gov.ciaboc.sso.portal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.access.AccessReader;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The home page after sign-in: every connected application, and whether this person may open it. */
@RestController
class PortalController {

    private final JdbcClient jdbc;

    PortalController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param roleName the person's role there, or null when they have no access */
    record Tile(UUID id, String name, String description, String icon, String launchUrl, String roleName, Instant lastOpenedAt) {
    }

    @GetMapping("/api/portal/applications")
    List<Tile> applications(@AuthenticationPrincipal CurrentAccount me) {
        return jdbc.sql("""
                        SELECT a.id, a.name, a.description, a.icon, r.name AS role_name,
                               CASE WHEN g.id IS NOT NULL THEN a.launch_url END AS launch_url,
                        """ + AccessReader.LAST_OPENED + """
                         AS last_opened_at
                        FROM application a
                        LEFT JOIN access_grant g ON g.application_id = a.id AND g.account_id = :me
                        LEFT JOIN app_role r ON r.id = g.role_id
                        WHERE a.enabled AND NOT a.built_in
                        ORDER BY (g.id IS NULL), lower(a.name)
                        """)
                .param("me", me.id())
                .query((row, n) -> new Tile(row.getObject("id", UUID.class), row.getString("name"), row.getString("description"),
                        row.getString("icon"), row.getString("launch_url"), row.getString("role_name"),
                        Times.read(row, "last_opened_at")))
                .list();
    }
}
