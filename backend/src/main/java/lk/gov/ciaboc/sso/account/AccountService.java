package lk.gov.ciaboc.sso.account;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.access.AccessRequest;
import lk.gov.ciaboc.sso.access.AccessService;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SignInService;
import lk.gov.ciaboc.sso.signout.SignOutService;
import lk.gov.ciaboc.sso.web.Problem;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Creating and changing accounts. Every change is written to the activity log in the same transaction. */
@Service
public class AccountService {

    private final AccountRepository accounts;
    private final AccessService access;
    private final Passwords passwords;
    private final SignInService signIn;
    private final SignOutService signOut;
    private final AuditService audit;
    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AccountService(AccountRepository accounts, AccessService access, Passwords passwords, SignInService signIn,
            SignOutService signOut, AuditService audit, JdbcClient jdbc, TransactionTemplate transaction, Clock clock) {
        this.accounts = accounts;
        this.access = access;
        this.passwords = passwords;
        this.signIn = signIn;
        this.signOut = signOut;
        this.audit = audit;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** A new account and its temporary password, which is shown once and never stored in readable form. */
    public record NewAccount(UUID id, String temporaryPassword) {
    }

    @Transactional
    public NewAccount create(AccountDetails details, List<AccessRequest> wanted, CurrentAccount by) {
        requireFree(details, null);
        String temporaryPassword = passwords.newTemporaryPassword();
        Account account = new Account(details.username(), details.fullName(), details.email(), clock.instant());
        account.changePassword(passwords.hash(temporaryPassword), true, clock.instant());
        accounts.saveAndFlush(account);
        List<String> given = access.replace(account, wanted, by);
        audit.entry(AuditAction.ACCOUNT_CREATED).about(account)
                .detail("Username " + account.getUsername() + ". " + (given.isEmpty() ? "No access yet" : String.join("; ", given)))
                .write();
        return new NewAccount(account.getId(), temporaryPassword);
    }

    @Transactional
    public void update(UUID id, AccountDetails details, CurrentAccount by) {
        Account account = changeable(id, by);
        requireFree(details, id);
        String before = summary(account);
        account.rename(details.username(), details.fullName(), details.email(), clock.instant());
        String after = summary(account);
        if (!before.equals(after)) {
            audit.entry(AuditAction.ACCOUNT_CHANGED).about(account).detail(before + " → " + after).write();
        }
    }

    @Transactional
    public void changeAccess(UUID id, List<AccessRequest> wanted, CurrentAccount by) {
        access.lockAdministrators();
        Account account = changeable(id, by);
        List<String> changes = access.replace(account, wanted, by);
        access.requireAnAdministrator();
        if (!changes.isEmpty()) {
            audit.entry(AuditAction.ACCESS_CHANGED).about(account).detail(String.join("; ", changes)).write();
        }
    }

    @Transactional
    public void setEnabled(UUID id, boolean enabled, CurrentAccount by) {
        access.lockAdministrators();
        Account account = changeable(id, by);
        requireNotSelf(account, by, "You cannot switch off your own account.");
        if (account.isEnabled() == enabled) {
            return;
        }
        account.setEnabled(enabled, clock.instant());
        accounts.flush();
        access.requireAnAdministrator();
        if (!enabled) {
            signOut.account(id);
        }
        audit.entry(enabled ? AuditAction.ACCOUNT_ENABLED : AuditAction.ACCOUNT_DISABLED).about(account).write();
    }

    /** @return the new temporary password */
    @Transactional
    public String resetPassword(UUID id, CurrentAccount by) {
        Account account = changeable(id, by);
        requireNotSelf(account, by, "Use \"My account\" to change your own password.");
        String temporaryPassword = passwords.newTemporaryPassword();
        account.changePassword(passwords.hash(temporaryPassword), true, clock.instant());
        removeLock(id);
        signOut.account(id);
        audit.entry(AuditAction.PASSWORD_RESET).about(account).write();
        return temporaryPassword;
    }

    @Transactional
    public void unlock(UUID id, CurrentAccount by) {
        Account account = changeable(id, by);
        removeLock(id);
        audit.entry(AuditAction.ACCOUNT_UNLOCKED).about(account).write();
    }

    /** Ends every session of this person: in the SSO and in all applications. */
    @Transactional
    public void signOutEverywhere(UUID id, CurrentAccount by) {
        Account account = changeable(id, by);
        account.endSessions();
        signOut.account(id);
        audit.entry(AuditAction.ACCOUNT_SIGNED_OUT).about(account).write();
    }

    /**
     * Somebody changes their own password. Not one transaction: a wrong current password must stay counted.
     *
     * @param currentPassword not needed while the temporary password is being replaced; it was typed a moment ago
     */
    public Account changeOwnPassword(CurrentAccount me, String currentPassword, String newPassword) {
        Account account = accounts.findById(me.id()).orElseThrow();
        if (!account.isMustChangePassword() && (currentPassword == null || !signIn.passwordIsRight(account, currentPassword))) {
            throw Problem.field("currentPassword", "This is not your current password");
        }
        String problem = passwords.problemWith(newPassword, account.getUsername());
        if (problem != null) {
            throw Problem.field("newPassword", problem);
        }
        if (passwords.matches(newPassword, account.getPasswordHash())) {
            throw Problem.field("newPassword", "Choose a password that is different from the current one");
        }
        String hash = passwords.hash(newPassword);
        return transaction.execute(status -> {
            Account saved = accounts.findById(me.id()).orElseThrow();
            saved.changePassword(hash, false, clock.instant());
            signOut.otherSessions(me.id(), me.sid());
            audit.entry(AuditAction.PASSWORD_CHANGED).about(saved).write();
            return saved;
        });
    }

    private Account changeable(UUID id, CurrentAccount by) {
        Account account = accounts.findById(id).orElseThrow(() -> Problem.notFound("This account does not exist."));
        access.requireMayChange(account, by);
        return account;
    }

    private static void requireNotSelf(Account account, CurrentAccount by, String message) {
        if (account.getId().equals(by.id())) {
            throw Problem.forbidden(message);
        }
    }

    private void requireFree(AccountDetails details, UUID self) {
        accounts.findByUsername(details.username()).filter(other -> !other.getId().equals(self)).ifPresent(other -> {
            throw Problem.field("username", "This username is already taken");
        });
        if (details.email() != null) {
            accounts.findByEmail(details.email()).filter(other -> !other.getId().equals(self)).ifPresent(other -> {
                throw Problem.field("email", "Another account already uses this email address");
            });
        }
    }

    private void removeLock(UUID id) {
        jdbc.sql("UPDATE account SET failed_sign_ins = 0, locked_until = NULL WHERE id = :id").param("id", id).update();
    }

    private static String summary(Account account) {
        return account.getFullName() + " (" + account.getUsername()
                + (account.getEmail() == null ? "" : ", " + account.getEmail()) + ")";
    }
}
