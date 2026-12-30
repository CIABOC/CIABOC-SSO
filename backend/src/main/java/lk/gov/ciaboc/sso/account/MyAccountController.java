package lk.gov.ciaboc.sso.account;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SsoSessions;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What everybody can see and do about their own account. */
@RestController
@RequestMapping("/api/account")
class MyAccountController {

    private final AccountService service;
    private final AccountRepository accounts;
    private final SsoSessions sessions;

    MyAccountController(AccountService service, AccountRepository accounts, SsoSessions sessions) {
        this.service = service;
        this.accounts = accounts;
        this.sessions = sessions;
    }

    record MyAccount(String username, String fullName, String email, String roleName, Instant signedInAt) {
    }

    record PasswordChange(@Size(max = 200) String currentPassword,
            @NotBlank(message = "Enter a new password") @Size(max = 200) String newPassword) {
    }

    @GetMapping
    MyAccount mine(@AuthenticationPrincipal CurrentAccount me) {
        Account account = accounts.findById(me.id()).orElseThrow();
        return new MyAccount(account.getUsername(), account.getFullName(), account.getEmail(), me.roleName(), me.signedInAt());
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal CurrentAccount me, @Valid @RequestBody PasswordChange body,
            HttpServletRequest request) {
        sessions.keep(request, service.changeOwnPassword(me, body.currentPassword(), body.newPassword()));
    }
}
