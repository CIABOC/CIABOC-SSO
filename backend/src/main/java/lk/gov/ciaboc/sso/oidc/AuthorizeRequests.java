package lk.gov.ciaboc.sso.oidc;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Helpers for the address an application sends the browser to when somebody has to sign in. */
final class AuthorizeRequests {

    static final String PATH = "/oauth2/authorize";

    private AuthorizeRequests() {
    }

    static boolean matches(HttpServletRequest request) {
        return PATH.equals(request.getRequestURI());
    }

    /** This request's own address (path and query only), so the login page can come back to it afterwards. */
    static String encodedAddress(HttpServletRequest request) {
        String query = request.getQueryString();
        return encode(query == null ? PATH : PATH + "?" + query);
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
