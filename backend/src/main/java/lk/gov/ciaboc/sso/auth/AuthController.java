package lk.gov.ciaboc.sso.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.application.ApplicationRepository;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.signout.SignOutService;
import lk.gov.ciaboc.sso.web.Problem;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Signing in to and out of the SSO itself. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final SignInService signIn;
    private final SignOutService signOut;
    private final SsoSessions sessions;
    private final ApplicationRepository applications;
    private final AuditService audit;

    AuthController(SignInService signIn, SignOutService signOut, SsoSessions sessions, ApplicationRepository applications,
            AuditService audit) {
        this.signIn = signIn;
        this.signOut = signOut;
        this.sessions = sessions;
        this.applications = applications;
        this.audit = audit;
    }

    record SignInRequest(@NotBlank(message = "Enter your username") @Size(max = 100) String username,
            @NotBlank(message = "Enter your password") @Size(max = 200) String password) {
    }

    /** The signed-in person as the pages need it; {@code account} is null when nobody is signed in. */
    record Session(AccountView account) {
    }

    record AccountView(String id, String username, String fullName, boolean mustChangePassword, String roleName,
            List<String> permissions) {

        static AccountView of(CurrentAccount account) {
            return new AccountView(account.getName(), account.username(), account.fullName(), account.mustChangePassword(),
                    account.roleName(), account.mustChangePassword() ? List.of() : account.permissions().stream().sorted().toList());
        }
    }

    record ApplicationView(String name, String icon, boolean enabled) {
    }

    /** Asking for the token writes it to the cookie, which the pages then send back as a header. */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf(CsrfToken token) {
        token.getToken();
    }

    @GetMapping("/session")
    Session session(@AuthenticationPrincipal CurrentAccount account) {
        return new Session(account == null ? null : AccountView.of(account));
    }

    /** "Sign in to continue to ..." - only the name, and only for somebody who already knows the client id. */
    @GetMapping("/application")
    ApplicationView application(@RequestParam String clientId) {
        return applications.findByClientId(clientId).filter(application -> !application.isBuiltIn())
                .map(application -> new ApplicationView(application.getName(), application.getIcon(), application.isEnabled()))
                .orElseThrow(() -> Problem.notFound("This application does not exist."));
    }

    @PostMapping("/login")
    Session login(@Valid @RequestBody SignInRequest body, HttpServletRequest request) {
        Account account = signIn.signIn(body.username(), body.password(), request.getRemoteAddr());
        sessions.start(request, account);
        return session(sessions.current(request).orElseThrow());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal CurrentAccount account, HttpServletRequest request) {
        if (account != null) {
            signOut.session(account.sid());
            audit.entry(AuditAction.SIGN_OUT).about(account.id(), account.fullName()).write();
        }
        sessions.end(request);
    }
}
