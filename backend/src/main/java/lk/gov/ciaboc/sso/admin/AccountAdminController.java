package lk.gov.ciaboc.sso.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.access.AccessRequest;
import lk.gov.ciaboc.sso.account.AccountDetails;
import lk.gov.ciaboc.sso.account.AccountService;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Accounts: create, edit, access, status, passwords. */
@RestController
@RequestMapping("/api/admin/accounts")
class AccountAdminController {

    private final AccountService service;
    private final AccountQueries queries;

    AccountAdminController(AccountService service, AccountQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    record CreateRequest(@NotNull @Valid AccountDetails details, @NotNull List<@Valid AccessRequest> access) {
    }

    record AccessList(@NotNull List<@Valid AccessRequest> access) {
    }

    record StatusRequest(@NotNull(message = "Say whether the account is switched on") Boolean enabled) {
    }

    record TemporaryPassword(String temporaryPassword) {
    }

    @GetMapping
    AccountQueries.AccountPage list(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "ALL") AccountQueries.Status status,
            @RequestParam(required = false) UUID applicationId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.page(search, status, applicationId, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/{id}")
    AccountQueries.AccountView one(@PathVariable UUID id) {
        return queries.one(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountService.NewAccount create(@Valid @RequestBody CreateRequest body, @AuthenticationPrincipal CurrentAccount me) {
        return service.create(body.details(), body.access(), me);
    }

    @PutMapping("/{id}")
    AccountQueries.AccountView update(@PathVariable UUID id, @Valid @RequestBody AccountDetails details,
            @AuthenticationPrincipal CurrentAccount me) {
        service.update(id, details, me);
        return queries.one(id);
    }

    @PutMapping("/{id}/access")
    AccountQueries.AccountView changeAccess(@PathVariable UUID id, @Valid @RequestBody AccessList body,
            @AuthenticationPrincipal CurrentAccount me) {
        service.changeAccess(id, body.access(), me);
        return queries.one(id);
    }

    @PostMapping("/{id}/status")
    AccountQueries.AccountView setEnabled(@PathVariable UUID id, @Valid @RequestBody StatusRequest body,
            @AuthenticationPrincipal CurrentAccount me) {
        service.setEnabled(id, body.enabled(), me);
        return queries.one(id);
    }

    @PostMapping("/{id}/reset-password")
    TemporaryPassword resetPassword(@PathVariable UUID id, @AuthenticationPrincipal CurrentAccount me) {
        return new TemporaryPassword(service.resetPassword(id, me));
    }

    @PostMapping("/{id}/unlock")
    AccountQueries.AccountView unlock(@PathVariable UUID id, @AuthenticationPrincipal CurrentAccount me) {
        service.unlock(id, me);
        return queries.one(id);
    }

    @PostMapping("/{id}/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signOut(@PathVariable UUID id, @AuthenticationPrincipal CurrentAccount me) {
        service.signOutEverywhere(id, me);
    }
}
