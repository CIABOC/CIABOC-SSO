package lk.gov.ciaboc.sso.audit;

import java.time.Clock;
import java.util.UUID;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Writes the activity log. An entry is part of the caller's transaction: if the change is rolled back, so is its entry.
 *
 * <p>Usage: {@code audit.entry(ACCOUNT_DISABLED).about(account).write()}. Who did it and from which address is
 * filled in from the current request.
 */
@Service
public class AuditService {

    private final JdbcClient jdbc;
    private final Clock clock;

    AuditService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Entry entry(AuditAction action) {
        return new Entry(action);
    }

    public final class Entry {

        private final AuditAction action;
        private UUID actorId;
        private String actorName;
        private UUID accountId;
        private String accountName;
        private UUID applicationId;
        private String applicationName;
        private String detail;

        private Entry(AuditAction action) {
            this.action = action;
            Authentication signedIn = SecurityContextHolder.getContext().getAuthentication();
            if (signedIn != null && signedIn.getPrincipal() instanceof CurrentAccount current) {
                by(current.id(), current.fullName());
            }
        }

        /** Only needed when nobody is signed in yet, such as during the sign-in itself. */
        public Entry by(UUID id, String name) {
            this.actorId = id;
            this.actorName = name;
            return this;
        }

        public Entry about(Account account) {
            return about(account.getId(), account.getFullName());
        }

        public Entry about(UUID accountId, String name) {
            this.accountId = accountId;
            this.accountName = name;
            return this;
        }

        public Entry in(UUID applicationId, String name) {
            this.applicationId = applicationId;
            this.applicationName = name;
            return this;
        }

        public Entry detail(String detail) {
            this.detail = detail != null && detail.length() > 1000 ? detail.substring(0, 997) + "..." : detail;
            return this;
        }

        public void write() {
            jdbc.sql("""
                    INSERT INTO audit_event (occurred_at, action, actor_id, actor_name, account_id, account_name,
                                             application_id, application_name, detail, ip_address)
                    VALUES (:at, :action, :actorId, :actorName, :accountId, :accountName,
                            :applicationId, :applicationName, :detail, :ip)
                    """)
                    .param("at", Times.param(clock.instant()))
                    .param("action", action.name())
                    .param("actorId", actorId)
                    .param("actorName", actorName)
                    .param("accountId", accountId)
                    .param("accountName", accountName)
                    .param("applicationId", applicationId)
                    .param("applicationName", applicationName)
                    .param("detail", detail)
                    .param("ip", clientAddress())
                    .update();
        }
    }

    private static String clientAddress() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest().getRemoteAddr() : null;
    }
}
