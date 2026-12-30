package lk.gov.ciaboc.sso.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * Accepts the CSRF token from the request header only, never from a form field. Pages on other ports of the same host
 * can read this cookie (cookies ignore ports) and could post a form, but a browser does not let them send this header.
 */
public final class HeaderCsrfTokenHandler extends CsrfTokenRequestAttributeHandler {

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
        return request.getHeader(token.getHeaderName());
    }
}
