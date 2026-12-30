package lk.gov.ciaboc.sso.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lk.gov.ciaboc.sso.config.SsoProperties;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Stops password guessing: a few tries per account, then a pause; and a wider limit per IP address. */
@Component
class SignInAttempts {

    enum Result {
        /** The password may be checked. */
        ALLOWED,
        /** The password may be checked, but if it is wrong the account is now locked. */
        LAST_TRY,
        LOCKED
    }

    private record Failures(int count, Instant since) {
    }

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SsoProperties.SignIn limits;
    private final Map<String, Failures> byAddress = new ConcurrentHashMap<>();

    SignInAttempts(JdbcClient jdbc, Clock clock, SsoProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.limits = properties.signIn();
    }

    /**
     * Counts the attempt before the password is checked, in one database statement. Many attempts sent at the same
     * moment therefore still get only {@code maxAttempts} checks between them.
     */
    Result begin(UUID accountId) {
        Instant now = clock.instant();
        return jdbc.sql("""
                        UPDATE account
                        SET failed_sign_ins = CASE WHEN locked_until IS NULL THEN failed_sign_ins + 1 ELSE 1 END,
                            locked_until = CASE WHEN (CASE WHEN locked_until IS NULL THEN failed_sign_ins + 1 ELSE 1 END) >= :max
                                                THEN CAST(:until AS timestamptz) END
                        WHERE id = :id AND (locked_until IS NULL OR locked_until <= :now)
                        RETURNING locked_until IS NOT NULL
                        """)
                .param("max", limits.maxAttempts())
                .param("until", Times.param(now.plus(limits.lockDuration())))
                .param("id", accountId)
                .param("now", Times.param(now))
                .query(Boolean.class)
                .optional()
                .map(last -> last ? Result.LAST_TRY : Result.ALLOWED)
                .orElse(Result.LOCKED);
    }

    /** The password was right. */
    void succeeded(UUID accountId) {
        jdbc.sql("UPDATE account SET failed_sign_ins = 0, locked_until = NULL WHERE id = :id").param("id", accountId).update();
    }

    boolean isBlocked(String address) {
        Failures failures = byAddress.get(address);
        return failures != null && isRecent(failures) && failures.count() >= limits.maxFailuresPerAddress();
    }

    void failedFrom(String address) {
        byAddress.compute(address, (key, failures) -> failures != null && isRecent(failures)
                ? new Failures(failures.count() + 1, failures.since())
                : new Failures(1, clock.instant()));
    }

    private boolean isRecent(Failures failures) {
        return failures.since().plus(limits.lockDuration()).isAfter(clock.instant());
    }

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    void forgetOldAddresses() {
        byAddress.values().removeIf(failures -> !isRecent(failures));
    }
}
