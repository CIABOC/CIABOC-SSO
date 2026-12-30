package lk.gov.ciaboc.sso.admin;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.audit.AuditQueries;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SsoPermission;
import lk.gov.ciaboc.sso.config.SsoProperties;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Figures for the admin dashboard. Days are counted in the configured time zone (Asia/Colombo). */
@RestController
class OverviewController {

    private static final int DAYS = 14;

    record Accounts(int total, int active, int disabled, int locked, int neverSignedIn) {
    }

    record Day(LocalDate date, int signIns, int failed) {
    }

    record ApplicationUse(UUID id, String name, String icon, boolean enabled, int people, int signIns, boolean signOutFailing) {
    }

    /** @param recent empty for people who may not see the activity log */
    record Overview(Accounts accounts, List<Day> days, List<ApplicationUse> applications, List<AuditQueries.AuditView> recent) {
    }

    private final JdbcClient jdbc;
    private final AuditQueries audit;
    private final Clock clock;
    private final SsoProperties properties;

    OverviewController(JdbcClient jdbc, AuditQueries audit, Clock clock, SsoProperties properties) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
        this.properties = properties;
    }

    @GetMapping("/api/admin/overview")
    Overview overview(@AuthenticationPrincipal CurrentAccount me) {
        LocalDate first = LocalDate.now(clock.withZone(properties.timeZone())).minusDays(DAYS - 1);
        return new Overview(accounts(), days(first), applications(first),
                me.may(SsoPermission.VIEW_AUDIT) ? audit.latest(8) : List.of());
    }

    private Accounts accounts() {
        return jdbc.sql("""
                        SELECT count(*) AS total,
                               count(*) FILTER (WHERE enabled) AS active,
                               count(*) FILTER (WHERE NOT enabled) AS disabled,
                               count(*) FILTER (WHERE locked_until > :now) AS locked,
                               count(*) FILTER (WHERE enabled AND last_sign_in_at IS NULL) AS never
                        FROM account
                        """)
                .param("now", Times.param(clock.instant()))
                .query((row, n) -> new Accounts(row.getInt("total"), row.getInt("active"), row.getInt("disabled"),
                        row.getInt("locked"), row.getInt("never")))
                .single();
    }

    /** One entry per day, including days on which nothing happened. */
    private List<Day> days(LocalDate first) {
        return jdbc.sql("""
                        SELECT CAST(d.day AS date) AS day,
                               count(e.id) FILTER (WHERE e.action = 'SIGN_IN') AS sign_ins,
                               count(e.id) FILTER (WHERE e.action = 'SIGN_IN_FAILED') AS failed
                        FROM generate_series(CAST(:first AS timestamp), CAST(:first AS timestamp) + make_interval(days => :days), interval '1 day') AS d (day)
                        LEFT JOIN audit_event e ON e.action IN ('SIGN_IN', 'SIGN_IN_FAILED')
                             AND e.occurred_at >= d.day AT TIME ZONE :zone
                             AND e.occurred_at < (d.day + interval '1 day') AT TIME ZONE :zone
                        GROUP BY d.day ORDER BY d.day
                        """)
                .param("first", first).param("days", DAYS - 1).param("zone", properties.timeZone().getId())
                .query((row, n) -> new Day(row.getObject("day", LocalDate.class), row.getInt("sign_ins"), row.getInt("failed")))
                .list();
    }

    private List<ApplicationUse> applications(LocalDate first) {
        return jdbc.sql("""
                        SELECT a.id, a.name, a.icon, a.enabled,
                               (SELECT count(*) FROM access_grant g WHERE g.application_id = a.id) AS people,
                               (SELECT count(*) FROM audit_event e WHERE e.action = 'APPLICATION_SIGN_IN'
                                AND e.application_id = a.id AND e.occurred_at >= :since) AS sign_ins,
                               (a.backchannel_error_at IS NOT NULL
                                AND a.backchannel_error_at > COALESCE(a.backchannel_ok_at, '-infinity')) AS failing
                        FROM application a WHERE NOT a.built_in ORDER BY lower(a.name)
                        """)
                .param("since", Times.param(first.atStartOfDay(properties.timeZone()).toInstant()))
                .query((row, n) -> new ApplicationUse(row.getObject("id", UUID.class), row.getString("name"), row.getString("icon"),
                        row.getBoolean("enabled"), row.getInt("people"), row.getInt("sign_ins"), row.getBoolean("failing")))
                .list();
    }
}
