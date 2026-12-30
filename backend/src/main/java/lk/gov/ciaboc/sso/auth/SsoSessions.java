package lk.gov.ciaboc.sso.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lk.gov.ciaboc.sso.access.AccessReader;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.config.SsoProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The SSO's own browser session. It holds only who signed in and when; everything else is looked up on each request.
 * Sessions live in memory, so restarting the SSO asks people to sign in again. Applications keep their own sessions.
 */
@Component
public class SsoSessions {

    private static final String ATTRIBUTE = SsoSessions.class.getName();

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SsoProperties properties;

    SsoSessions(JdbcClient jdbc, Clock clock, SsoProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.properties = properties;
    }

    private record SignIn(UUID accountId, UUID stamp, Instant signedInAt) implements Serializable {
    }

    /** Begins a new session. The previous one is thrown away, so a session id known to somebody else is useless. */
    public void start(HttpServletRequest request, Account account) {
        end(request);
        request.getSession(true).setAttribute(ATTRIBUTE,
                new SignIn(account.getId(), account.getSecurityStamp(), clock.instant()));
    }

    /** Keeps this session alive after its owner changed their own password; all their other sessions end. */
    public void keep(HttpServletRequest request, Account account) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(ATTRIBUTE) instanceof SignIn signIn) {
            session.setAttribute(ATTRIBUTE, new SignIn(account.getId(), account.getSecurityStamp(), signIn.signedInAt()));
        }
    }

    public void end(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    /** Who is signed in, or empty. Ends the session when it is too old or the account may no longer use it. */
    public Optional<CurrentAccount> current(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(ATTRIBUTE) instanceof SignIn signIn)) {
            return Optional.empty();
        }
        Optional<CurrentAccount> account = Optional.empty();
        if (signIn.signedInAt().plus(properties.maxSession()).isAfter(clock.instant())) {
            account = load(signIn, sid(session));
        }
        if (account.isEmpty()) {
            session.invalidate();
        }
        return account;
    }

    private Optional<CurrentAccount> load(SignIn signIn, String sid) {
        return jdbc.sql("SELECT a.username, a.full_name, a.must_change_password, g.role_name, g.permissions" + """
                         FROM account a
                         LEFT JOIN (SELECT g.account_id, r.name AS role_name,
                        """ + AccessReader.PERMISSION_CODES + """
                         AS permissions
                                    FROM access_grant g
                                    JOIN application sso ON sso.id = g.application_id AND sso.client_id = 'sso'
                                    JOIN app_role r ON r.id = g.role_id
                                    WHERE g.account_id = :account) g ON g.account_id = a.id
                         WHERE a.id = :account AND a.enabled AND a.security_stamp = :stamp
                        """)
                .param("account", signIn.accountId())
                .param("stamp", signIn.stamp())
                .query((row, n) -> new CurrentAccount(signIn.accountId(), row.getString("username"),
                        row.getString("full_name"), row.getBoolean("must_change_password"), row.getString("role_name"),
                        Set.copyOf(AccessReader.strings(row.getArray("permissions"))), signIn.signedInAt(),
                        new SessionReference(sid, signIn.stamp())))
                .optional();
    }

    /**
     * What applications receive as "sid". A hash, because the session id itself must stay secret. Spring's
     * authorization server uses the same formula when it checks a sign-out request.
     */
    static String sid(HttpSession session) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(session.getId().getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
