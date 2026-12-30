package lk.gov.ciaboc.sso.oidc;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Removes finished sign-ins that nothing refers to any more. The activity log is never touched. */
@Component
class AuthorizationCleanup {

    /** An application needs its ID token to sign somebody out, so tokens are kept much longer than they are valid. */
    private static final Duration KEEP_TOKENS = Duration.ofDays(7);
    private static final Duration KEEP_SESSIONS = Duration.ofDays(90);

    private final JdbcClient jdbc;
    private final Clock clock;

    AuthorizationCleanup(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 6, timeUnit = TimeUnit.HOURS)
    void removeOld() {
        jdbc.sql("""
                        DELETE FROM oauth2_authorization
                        WHERE COALESCE(oidc_id_token_issued_at, authorization_code_issued_at, access_token_issued_at) < :before
                        """)
                .param("before", Times.param(clock.instant().minus(KEEP_TOKENS))).update();
        jdbc.sql("DELETE FROM application_session WHERE signed_in_at < :before")
                .param("before", Times.param(clock.instant().minus(KEEP_SESSIONS))).update();
    }
}
