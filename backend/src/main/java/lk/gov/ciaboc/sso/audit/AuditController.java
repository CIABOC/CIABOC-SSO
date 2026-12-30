package lk.gov.ciaboc.sso.audit;

import static lk.gov.ciaboc.sso.audit.AuditAction.ACCOUNT_LOCKED;
import static lk.gov.ciaboc.sso.audit.AuditAction.APPLICATION_DENIED;
import static lk.gov.ciaboc.sso.audit.AuditAction.APPLICATION_SIGN_IN;
import static lk.gov.ciaboc.sso.audit.AuditAction.PASSWORD_CHANGED;
import static lk.gov.ciaboc.sso.audit.AuditAction.SIGN_IN;
import static lk.gov.ciaboc.sso.audit.AuditAction.SIGN_IN_FAILED;
import static lk.gov.ciaboc.sso.audit.AuditAction.SIGN_OUT;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lk.gov.ciaboc.sso.config.SsoProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The activity log. It can only be read; nothing in the SSO changes or deletes an entry. */
@RestController
class AuditController {

    /** The two halves of the log: people signing in, and administrators changing things. */
    enum Kind {
        ALL(EnumSet.allOf(AuditAction.class)),
        SIGN_INS(EnumSet.of(SIGN_IN, SIGN_IN_FAILED, ACCOUNT_LOCKED, SIGN_OUT, PASSWORD_CHANGED, APPLICATION_SIGN_IN, APPLICATION_DENIED)),
        CHANGES(EnumSet.complementOf(EnumSet.of(SIGN_IN, SIGN_IN_FAILED, ACCOUNT_LOCKED, SIGN_OUT, PASSWORD_CHANGED,
                APPLICATION_SIGN_IN, APPLICATION_DENIED))),
        PROBLEMS(EnumSet.of(SIGN_IN_FAILED, ACCOUNT_LOCKED, APPLICATION_DENIED, AuditAction.SIGN_OUT_UNDELIVERED));

        private final Set<AuditAction> actions;

        Kind(Set<AuditAction> actions) {
            this.actions = actions;
        }

        List<String> names() {
            return actions.stream().map(Enum::name).toList();
        }
    }

    record AuditPage(List<AuditQueries.AuditView> entries, boolean more) {
    }

    private final AuditQueries queries;
    private final SsoProperties properties;

    AuditController(AuditQueries queries, SsoProperties properties) {
        this.queries = queries;
        this.properties = properties;
    }

    /** @param before id of the last entry already shown, for "show more" */
    @GetMapping("/api/admin/audit")
    AuditPage list(@RequestParam(defaultValue = "ALL") Kind kind, @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) UUID accountId, @RequestParam(required = false) UUID applicationId,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Long before, @RequestParam(defaultValue = "50") int size) {
        int wanted = Math.clamp(size, 1, 200);
        List<AuditQueries.AuditView> entries = queries.find(new AuditQueries.Filter(kind.names(), search, accountId, applicationId,
                from == null ? null : from.atStartOfDay(properties.timeZone()).toInstant(),
                to == null ? null : to.plusDays(1).atStartOfDay(properties.timeZone()).toInstant(), before), wanted + 1);
        boolean more = entries.size() > wanted;
        return new AuditPage(more ? entries.subList(0, wanted) : entries, more);
    }
}
