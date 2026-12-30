package lk.gov.ciaboc.sso.setup;

import java.time.Clock;
import java.util.List;
import lk.gov.ciaboc.sso.access.AccessGrant;
import lk.gov.ciaboc.sso.access.AccessGrantRepository;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.account.AccountDetails;
import lk.gov.ciaboc.sso.account.AccountRepository;
import lk.gov.ciaboc.sso.account.Passwords;
import lk.gov.ciaboc.sso.application.AppRole;
import lk.gov.ciaboc.sso.application.AppRoleRepository;
import lk.gov.ciaboc.sso.application.ConnectedApplication;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.config.SsoProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first administrator, because nobody can sign in to create one. Also the way back in when every
 * administrator is locked out: start once with SSO_ADMIN_RESET=true.
 */
@Component
@Order(1)
class FirstRunSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstRunSetup.class);

    private final SsoProperties.Admin admin;
    private final AccountRepository accounts;
    private final AppRoleRepository roles;
    private final AccessGrantRepository grants;
    private final Passwords passwords;
    private final AuditService audit;
    private final JdbcClient jdbc;
    private final Clock clock;

    FirstRunSetup(SsoProperties properties, AccountRepository accounts, AppRoleRepository roles, AccessGrantRepository grants,
            Passwords passwords, AuditService audit, JdbcClient jdbc, Clock clock) {
        this.admin = properties.admin();
        this.accounts = accounts;
        this.roles = roles;
        this.grants = grants;
        this.passwords = passwords;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean first = accounts.count() == 0;
        if (!first && !admin.reset()) {
            return;
        }
        requireSettings();
        Account account = accounts.findByUsername(admin.username().strip()).orElseGet(() -> {
            AccountDetails details = new AccountDetails(admin.username(), admin.fullName(), null);
            return new Account(details.username(), details.fullName(), null, clock.instant());
        });
        if (!account.isEnabled()) {
            account.setEnabled(true, clock.instant());
        }
        // The password also stands in the settings file, so it has to be replaced at the first sign-in.
        account.changePassword(passwords.hash(admin.password()), true, clock.instant());
        accounts.saveAndFlush(account);
        jdbc.sql("UPDATE account SET failed_sign_ins = 0, locked_until = NULL WHERE id = :id").param("id", account.getId()).update();
        giveAdministratorRole(account);
        audit.entry(first ? AuditAction.ACCOUNT_CREATED : AuditAction.PASSWORD_RESET).by(null, "System").about(account)
                .detail(first ? "First administrator, from the settings file" : "SSO_ADMIN_RESET was used").write();
        if (first) {
            log.info("Created the first administrator \"{}\". The password must be changed at the first sign-in.", account.getUsername());
        } else {
            log.warn("The password of \"{}\" was set again because SSO_ADMIN_RESET=true. Set it back to false now.", account.getUsername());
        }
    }

    private void requireSettings() {
        if (admin.username() == null || !admin.username().strip().matches("[A-Za-z0-9._-]{3,50}")) {
            throw new IllegalStateException("Set SSO_ADMIN_USERNAME (3-50 letters, numbers, dots, hyphens, underscores).");
        }
        String problem = admin.password() == null || admin.password().isBlank() ? "It is empty"
                : passwords.problemWith(admin.password(), admin.username().strip());
        if (problem != null) {
            throw new IllegalStateException("SSO_ADMIN_PASSWORD cannot be used: " + problem + ".");
        }
    }

    private void giveAdministratorRole(Account account) {
        AppRole administrator = roles.findByApplicationClientIdAndCode(ConnectedApplication.SSO, "ADMINISTRATOR").orElseThrow();
        grants.findByAccountId(account.getId()).stream().filter(grant -> grant.getApplication().isBuiltIn()).findFirst()
                .ifPresentOrElse(grant -> grant.change(administrator, List.of(), clock.instant()),
                        () -> grants.save(new AccessGrant(account, administrator, List.of(), clock.instant())));
    }
}
