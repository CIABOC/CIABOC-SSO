package lk.gov.ciaboc.sso.oidc;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SsoSessionFilter;
import lk.gov.ciaboc.sso.auth.SsoSessions;
import lk.gov.ciaboc.sso.signout.SignOutService;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.authorization.oidc.authentication.OidcLogoutAuthenticationToken;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;

/**
 * Somebody pressed "Sign out" inside an application, which then sent the browser to /connect/logout. The
 * authorization server has already checked the request; this ends the SSO session and tells the other applications.
 */
@Component
class ApplicationSignOut implements LogoutHandler {

    private final SignOutService signOut;
    private final SsoSessions sessions;
    private final AuditService audit;

    ApplicationSignOut(SignOutService signOut, SsoSessions sessions, AuditService audit) {
        this.signOut = signOut;
        this.sessions = sessions;
        this.audit = audit;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        // From the ID token, because the SSO session may have ended by itself while the application was still open.
        String sid = ((OidcLogoutAuthenticationToken) authentication).getIdToken().getClaim("sid");
        if (sid != null) {
            signOut.session(sid);
        }
        CurrentAccount account = SsoSessionFilter.currentAccount(request);
        if (account != null) {
            signOut.session(account.sid());
            sessions.end(request);
            audit.entry(AuditAction.SIGN_OUT).by(account.id(), account.fullName())
                    .about(account.id(), account.fullName()).write();
        }
    }
}
