package lk.gov.ciaboc.sso.auth;

import java.time.Clock;
import java.util.Optional;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.account.AccountRepository;
import lk.gov.ciaboc.sso.account.Passwords;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.config.SsoProperties;
import lk.gov.ciaboc.sso.web.Problem;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Checks a username and password. The answer for an unknown username, a wrong password and a locked account is the
 * same, so that nobody can find out which usernames exist.
 */
@Service
public class SignInService {

    private final AccountRepository accounts;
    private final Passwords passwords;
    private final SignInAttempts attempts;
    private final AuditService audit;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final String refused;
    private final long lockMinutes;

    SignInService(AccountRepository accounts, Passwords passwords, SignInAttempts attempts, AuditService audit,
            JdbcClient jdbc, Clock clock, SsoProperties properties) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.attempts = attempts;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.lockMinutes = properties.signIn().lockDuration().toMinutes();
        this.refused = "The username or password is not correct. After " + properties.signIn().maxAttempts()
                + " wrong tries an account is locked for " + lockMinutes + " minutes.";
    }

    public Account signIn(String username, String password, String address) {
        if (attempts.isBlocked(address)) {
            throw Problem.of(HttpStatus.TOO_MANY_REQUESTS, 
                    "Too many failed sign-ins from this network. Try again in " + lockMinutes + " minutes.");
        }
        Optional<Account> found = accounts.findByUsername(username.strip());
        if (found.isEmpty()) {
            passwords.checkAgainstNothing(password);
            attempts.failedFrom(address);
            // The name is not logged: people sometimes type their password into the username box.
            audit.entry(AuditAction.SIGN_IN_FAILED).detail("Unknown username").write();
            throw Problem.of(HttpStatus.UNAUTHORIZED, refused);
        }
        Account account = found.get();
        if (!passwordIsRight(account, password)) {
            attempts.failedFrom(address);
            throw Problem.of(HttpStatus.UNAUTHORIZED, refused);
        }
        if (!account.isEnabled()) {
            audit.entry(AuditAction.SIGN_IN_FAILED).about(account).detail("The account is switched off").write();
            throw Problem.of(HttpStatus.UNAUTHORIZED, "This account is switched off. Ask an administrator.");
        }
        jdbc.sql("UPDATE account SET last_sign_in_at = :now WHERE id = :id")
                .param("now", Times.param(clock.instant())).param("id", account.getId()).update();
        audit.entry(AuditAction.SIGN_IN).by(account.getId(), account.getFullName()).about(account).write();
        return account;
    }

    /** Also used when somebody changes their own password, so an unattended screen cannot be used to guess it. */
    public boolean passwordIsRight(Account account, String password) {
        SignInAttempts.Result attempt = attempts.begin(account.getId());
        if (attempt == SignInAttempts.Result.LOCKED) {
            passwords.checkAgainstNothing(password);
            audit.entry(AuditAction.SIGN_IN_FAILED).about(account).detail("The account is locked").write();
            return false;
        }
        if (passwords.matches(password, account.getPasswordHash())) {
            attempts.succeeded(account.getId());
            return true;
        }
        audit.entry(AuditAction.SIGN_IN_FAILED).about(account).detail("Wrong password").write();
        if (attempt == SignInAttempts.Result.LAST_TRY) {
            audit.entry(AuditAction.ACCOUNT_LOCKED).about(account).detail("Too many wrong passwords").write();
        }
        return false;
    }
}
