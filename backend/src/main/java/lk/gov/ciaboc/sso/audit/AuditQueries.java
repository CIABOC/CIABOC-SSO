package lk.gov.ciaboc.sso.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads the activity log, newest first. */
@Component
public class AuditQueries {

    public record AuditView(long id, Instant occurredAt, String action, UUID actorId, String actorName, UUID accountId,
            String accountName, String applicationName, String detail, String ipAddress) {
    }

    /** Null values are not filtered on. {@code from} is included, {@code until} is not. */
    record Filter(List<String> actions, String search, UUID accountId, UUID applicationId, Instant from, Instant until, Long before) {
    }

    private final JdbcClient jdbc;

    AuditQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<AuditView> latest(int count) {
        return jdbc.sql("SELECT * FROM audit_event ORDER BY id DESC LIMIT :count").param("count", count)
                .query((row, n) -> view(row)).list();
    }

    List<AuditView> find(Filter filter, int count) {
        StringBuilder where = new StringBuilder(" WHERE action IN (:actions)");
        Map<String, Object> params = new HashMap<>(Map.of("actions", filter.actions(), "count", count));
        if (filter.search() != null && !filter.search().isBlank()) {
            where.append(" AND position(lower(:search) IN lower(concat_ws(' ', actor_name, account_name, application_name, detail, ip_address))) > 0");
            params.put("search", filter.search().strip());
        }
        if (filter.accountId() != null) {
            where.append(" AND (account_id = :account OR actor_id = :account)");
            params.put("account", filter.accountId());
        }
        if (filter.applicationId() != null) {
            where.append(" AND application_id = :application");
            params.put("application", filter.applicationId());
        }
        if (filter.from() != null) {
            where.append(" AND occurred_at >= :from");
            params.put("from", Times.param(filter.from()));
        }
        if (filter.until() != null) {
            where.append(" AND occurred_at < :until");
            params.put("until", Times.param(filter.until()));
        }
        if (filter.before() != null) {
            where.append(" AND id < :before");
            params.put("before", filter.before());
        }
        return jdbc.sql("SELECT * FROM audit_event" + where + " ORDER BY id DESC LIMIT :count").params(params)
                .query((row, n) -> view(row)).list();
    }

    private static AuditView view(ResultSet row) throws SQLException {
        return new AuditView(row.getLong("id"), Times.read(row, "occurred_at"), row.getString("action"),
                row.getObject("actor_id", UUID.class), row.getString("actor_name"), row.getObject("account_id", UUID.class),
                row.getString("account_name"), row.getString("application_name"), row.getString("detail"), row.getString("ip_address"));
    }
}
