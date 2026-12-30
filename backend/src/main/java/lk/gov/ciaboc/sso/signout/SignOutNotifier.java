package lk.gov.ciaboc.sso.signout;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.web.Times;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Delivers the stored sign-out notices to the applications, and tries again when one cannot be reached. */
@Component
class SignOutNotifier {

    private static final Logger log = LoggerFactory.getLogger(SignOutNotifier.class);
    private static final Duration GIVE_UP_AFTER = Duration.ofHours(24);
    /** While a notice is being sent nobody else picks it up; if the SSO stops half-way it is sent again after this. */
    private static final Duration LEASE = Duration.ofMinutes(1);
    private static final List<Duration> WAIT = List.of(Duration.ofSeconds(5), Duration.ofSeconds(15),
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

    private final JdbcClient jdbc;
    private final LogoutTokens tokens;
    private final AuditService audit;
    private final Clock clock;
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    SignOutNotifier(JdbcClient jdbc, LogoutTokens tokens, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.tokens = tokens;
        this.audit = audit;
        this.clock = clock;
    }

    private record Notice(UUID id, UUID applicationId, String applicationName, String clientId, String url,
            UUID accountId, String accountName, String sid, int attempts, Instant createdAt) {
    }

    @Scheduled(fixedDelay = 1000)
    void deliver() {
        List<Notice> due = takeDue();
        if (due.isEmpty()) {
            return;
        }
        // In parallel, so that one application that does not answer cannot hold up the others.
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            due.forEach(notice -> executor.submit(() -> deliver(notice)));
        }
    }

    private List<Notice> takeDue() {
        Instant now = clock.instant();
        return jdbc.sql("""
                        WITH due AS (
                            UPDATE sign_out_notice SET attempts = attempts + 1, next_attempt_at = :lease
                            WHERE id IN (SELECT id FROM sign_out_notice WHERE next_attempt_at <= :now
                                         ORDER BY next_attempt_at LIMIT 20 FOR UPDATE SKIP LOCKED)
                            RETURNING *)
                        SELECT due.*, a.name AS application_name, a.client_id, a.backchannel_logout_url, p.full_name
                        FROM due
                        JOIN application a ON a.id = due.application_id
                        JOIN account p ON p.id = due.account_id
                        """)
                .param("lease", Times.param(now.plus(LEASE)))
                .param("now", Times.param(now))
                .query((row, n) -> new Notice(row.getObject("id", UUID.class), row.getObject("application_id", UUID.class),
                        row.getString("application_name"), row.getString("client_id"), row.getString("backchannel_logout_url"),
                        row.getObject("account_id", UUID.class), row.getString("full_name"), row.getString("sid"),
                        row.getInt("attempts"), Times.read(row, "created_at")))
                .list();
    }

    private void deliver(Notice notice) {
        try {
            String error = notice.url() == null ? null : send(notice);
            if (error == null) {
                jdbc.sql("DELETE FROM sign_out_notice WHERE id = :id").param("id", notice.id()).update();
                jdbc.sql("UPDATE application SET backchannel_ok_at = :now WHERE id = :id")
                        .param("now", Times.param(clock.instant())).param("id", notice.applicationId()).update();
            } else {
                failed(notice, error);
            }
        } catch (RuntimeException ex) {
            log.error("Sign-out notice {} for {} could not be processed", notice.id(), notice.clientId(), ex);
        }
    }

    /** @return what went wrong, or null when the application accepted the notice */
    private String send(Notice notice) {
        String token = tokens.create(notice.clientId(), notice.accountId(), notice.sid());
        try {
            HttpResponse<Void> response = http.send(HttpRequest.newBuilder(URI.create(notice.url()))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            "logout_token=" + URLEncoder.encode(token, StandardCharsets.UTF_8)))
                    .build(), HttpResponse.BodyHandlers.discarding());
            return response.statusCode() / 100 == 2 ? null : "The application answered with status " + response.statusCode();
        } catch (IOException | IllegalArgumentException ex) {
            return "The application could not be reached (" + ex.getClass().getSimpleName() + ")";
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "Interrupted while sending";
        }
    }

    private void failed(Notice notice, String error) {
        Instant now = clock.instant();
        log.warn("Sign-out notice to {} at {} failed (attempt {}): {}", notice.clientId(), notice.url(), notice.attempts(), error);
        jdbc.sql("UPDATE application SET backchannel_error_at = :now, backchannel_error = :error WHERE id = :id")
                .param("now", Times.param(now)).param("error", error).param("id", notice.applicationId()).update();
        if (notice.createdAt().plus(GIVE_UP_AFTER).isBefore(now)) {
            jdbc.sql("DELETE FROM sign_out_notice WHERE id = :id").param("id", notice.id()).update();
            audit.entry(AuditAction.SIGN_OUT_UNDELIVERED).about(notice.accountId(), notice.accountName())
                    .in(notice.applicationId(), notice.applicationName()).detail(error).write();
            return;
        }
        Duration wait = WAIT.get(Math.min(notice.attempts(), WAIT.size()) - 1);
        jdbc.sql("UPDATE sign_out_notice SET next_attempt_at = :next WHERE id = :id")
                .param("next", Times.param(now.plus(wait))).param("id", notice.id()).update();
    }
}
