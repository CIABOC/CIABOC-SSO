package lk.gov.ciaboc.sso.config;

import static lk.gov.ciaboc.sso.auth.SsoPermission.MANAGE_ACCOUNTS;
import static lk.gov.ciaboc.sso.auth.SsoPermission.MANAGE_ADMINISTRATORS;
import static lk.gov.ciaboc.sso.auth.SsoPermission.MANAGE_APPLICATIONS;
import static lk.gov.ciaboc.sso.auth.SsoPermission.VIEW_ACCOUNTS;
import static lk.gov.ciaboc.sso.auth.SsoPermission.VIEW_AUDIT;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lk.gov.ciaboc.sso.auth.HeaderCsrfTokenHandler;
import lk.gov.ciaboc.sso.auth.SsoSessionFilter;
import lk.gov.ciaboc.sso.auth.SsoSessions;
import lk.gov.ciaboc.sso.web.ApiError;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import tools.jackson.databind.json.JsonMapper;

/** Who may call what. The OpenID Connect endpoints have their own rules in OpenIdConnectConfig. */
@Configuration
class WebSecurityConfig {

    private static final String CONTENT_SECURITY_POLICY = "default-src 'self'; img-src 'self' data:; "
            + "style-src 'self' 'unsafe-inline'; font-src 'self' data:; connect-src 'self'; object-src 'none'; "
            + "base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    private final JsonMapper json;

    WebSecurityConfig(JsonMapper json) {
        this.json = json;
    }

    /** The JSON API used by the web pages. */
    @Bean
    @Order(2)
    SecurityFilterChain api(HttpSecurity http, SsoSessions sessions, SsoProperties properties) throws Exception {
        http.securityMatcher("/api/**");
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers("/api/auth/**").permitAll()
                // Allowed while the temporary password still has to be replaced; everything below is not.
                .requestMatchers("/api/account/password").authenticated()
                .requestMatchers("/api/account/**", "/api/portal/**").hasAuthority(SsoSessionFilter.READY)

                .requestMatchers(HttpMethod.GET, "/api/admin/overview", "/api/admin/accounts/**", "/api/admin/catalog")
                .hasAuthority(VIEW_ACCOUNTS)
                .requestMatchers("/api/admin/accounts/**").hasAuthority(MANAGE_ACCOUNTS)
                .requestMatchers("/api/admin/applications/**").hasAnyAuthority(MANAGE_APPLICATIONS, MANAGE_ADMINISTRATORS)
                .requestMatchers(HttpMethod.GET, "/api/admin/audit/**").hasAuthority(VIEW_AUDIT)
                .anyRequest().denyAll());

        CookieCsrfTokenRepository csrfTokens = new CookieCsrfTokenRepository();
        csrfTokens.setCookieName("SSO-XSRF-TOKEN");
        csrfTokens.setHeaderName("X-SSO-XSRF-TOKEN");
        csrfTokens.setCookiePath("/");
        csrfTokens.setCookieCustomizer(cookie -> cookie.httpOnly(false).secure(properties.https()).sameSite("Lax"));
        http.csrf(csrf -> csrf.csrfTokenRepository(csrfTokens).csrfTokenRequestHandler(new HeaderCsrfTokenHandler()));

        http.exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, error) -> answer(response, HttpStatus.UNAUTHORIZED, "Sign in first."))
                .accessDeniedHandler((request, response, error) ->
                        answer(response, HttpStatus.FORBIDDEN, "You do not have permission to do this.")));
        http.addFilterAfter(SsoSessionFilter.forApi(sessions), SecurityContextHolderFilter.class);
        withoutBrowserLogin(http);
        return http.build();
    }

    /** The web pages themselves: public files without any data in them. */
    @Bean
    @Order(3)
    SecurityFilterChain pages(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(requests -> requests
                .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/**").permitAll()
                .anyRequest().denyAll());
        http.headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.SAME_ORIGIN))
                .cacheControl(cache -> cache.disable()));   // set per file in PagesConfig
        http.csrf(AbstractHttpConfigurer::disable);         // only GET is allowed here
        withoutBrowserLogin(http);
        return http.build();
    }

    /** Signing in, sessions and sign-out are handled by AuthController and SsoSessions. */
    private static void withoutBrowserLogin(HttpSecurity http) throws Exception {
        // Spring would take every request for a new sign-in and change the session id each time. Requests sent at the
        // same moment would then fail, and applications could no longer be told which session has ended.
        http.sessionManagement(AbstractHttpConfigurer::disable);
        http.formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable);
    }

    private void answer(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getWriter(), ApiError.of(message));
    }
}
