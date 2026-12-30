package lk.gov.ciaboc.sso.signout;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ends sign-ins inside the applications. Each application a person signed in to is told through a "sign-out notice"
 * (OpenID Connect back-channel logout). Notices are stored with the change that caused them and sent afterwards by
 * {@link SignOutNotifier}, so none is lost when an application is down for a moment.
 */
@Service
public class SignOutService {

    /** Name of the database lock below. Any number that nothing else in this database uses. */
    private static final int SIGN_IN_LOCK = 7301;

    private final JdbcClient jdbc;
    private final Clock clock;

    SignOutService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Call this first in the transaction that signs a person in to an application. Whatever ends sessions then waits
     * until the sign-in is recorded and ends it too; or, when it came first, the sign-in waits and sees the change.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void beginSignIn() {
        jdbc.sql("SELECT pg_advisory_xact_lock_shared(" + SIGN_IN_LOCK + ")").query((row, n) -> true).single();
    }

    /** One SSO session ended: the person pressed "Sign out" in the portal or in an application. */
    @Transactional
    public void session(String sid) {
        end("s.sid = :sid", false, Map.of("sid", sid));
    }

    /** Every other session of this person, on any computer, except the given one. */
    @Transactional
    public void otherSessions(UUID accountId, String keepSid) {
        end("s.account_id = :account AND s.sid <> :keep", false, Map.of("account", accountId, "keep", keepSid));
    }

    /** This person, everywhere: switched off, password reset, or signed out by an administrator. */
    @Transactional
    public void account(UUID accountId) {
        end("s.account_id = :account", true, Map.of("account", accountId));
    }

    /** This person in one application only, because what they may do there has changed. */
    @Transactional
    public void accountFrom(UUID accountId, UUID applicationId) {
        end("s.account_id = :account AND s.application_id = :application", true,
                Map.of("account", accountId, "application", applicationId));
    }

    /** Everybody holding a role whose permissions have changed. */
    @Transactional
    public void everyoneWithRole(UUID roleId) {
        end("""
                EXISTS (SELECT 1 FROM access_grant g WHERE g.role_id = :role
                        AND g.account_id = s.account_id AND g.application_id = s.application_id)""",
                true, Map.of("role", roleId));
    }

    /** Everybody in one application, because it has been switched off. */
    @Transactional
    public void everyoneFrom(UUID applicationId) {
        end("s.application_id = :application", true, Map.of("application", applicationId));
    }

    /**
     * An application needs a moment to begin its own session after a sign-in, and a notice that overtook this would end
     * nothing. Notices about sessions younger than three seconds therefore wait that long.
     *
     * @param wholeAccount one notice per person and application, instead of one per session
     */
    private void end(String which, boolean wholeAccount, Map<String, ?> params) {
        jdbc.sql("SELECT pg_advisory_xact_lock(" + SIGN_IN_LOCK + ")").query((row, n) -> true).single();
        jdbc.sql("WITH ended AS (DELETE FROM application_session s WHERE " + which + """
                         RETURNING s.application_id, s.account_id, s.signed_in_at,
                        """ + (wholeAccount ? "CAST(NULL AS varchar) AS sid" : "s.sid") + """
                        )
                        INSERT INTO sign_out_notice (id, application_id, account_id, sid, created_at, next_attempt_at)
                        SELECT gen_random_uuid(), e.application_id, e.account_id, e.sid, :now,
                               greatest(:now, max(e.signed_in_at) + interval '3 seconds')
                        FROM ended e
                        JOIN application a ON a.id = e.application_id AND a.backchannel_logout_url IS NOT NULL
                        GROUP BY e.application_id, e.account_id, e.sid
                        """)
                .params(params)
                .param("now", Times.param(clock.instant()))
                .update();
    }
}
