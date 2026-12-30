package lk.gov.ciaboc.sso.oidc;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lk.gov.ciaboc.sso.access.AccessReader;
import lk.gov.ciaboc.sso.application.ApplicationRepository;
import lk.gov.ciaboc.sso.application.ConnectedApplication;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import lk.gov.ciaboc.sso.auth.SsoSessionFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Stands in front of /oauth2/authorize, after sign-in: only people who were given access to the application go
 * through. Everybody else sees a page that explains it, instead of an error inside the application.
 */
class AccessGuardFilter extends OncePerRequestFilter {

    private final AccessReader accessReader;
    private final ApplicationRepository applications;
    private final AuditService audit;

    AccessGuardFilter(AccessReader accessReader, ApplicationRepository applications, AuditService audit) {
        this.accessReader = accessReader;
        this.applications = applications;
        this.audit = audit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !AuthorizeRequests.matches(request) || SsoSessionFilter.currentAccount(request) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CurrentAccount account = SsoSessionFilter.currentAccount(request);
        if (account.mustChangePassword()) {
            response.sendRedirect("/change-password?continue=" + AuthorizeRequests.encodedAddress(request));
            return;
        }
        String clientId = request.getParameter("client_id");
        if (accessReader.find(account.id(), clientId).isEmpty()) {
            // The authorization server has already checked that this application exists.
            ConnectedApplication application = applications.findByClientId(clientId).orElseThrow();
            audit.entry(AuditAction.APPLICATION_DENIED).by(account.id(), account.fullName())
                    .about(account.id(), account.fullName()).in(application.getId(), application.getName())
                    .detail(application.isEnabled() ? "No access was given" : "The application is switched off").write();
            response.sendRedirect("/no-access?app=" + AuthorizeRequests.encode(clientId));
            return;
        }
        chain.doFilter(request, response);
    }
}
