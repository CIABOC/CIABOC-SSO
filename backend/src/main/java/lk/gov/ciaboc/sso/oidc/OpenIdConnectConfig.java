package lk.gov.ciaboc.sso.oidc;

import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lk.gov.ciaboc.sso.access.AccessReader;
import lk.gov.ciaboc.sso.application.ApplicationRepository;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.auth.SsoSessionFilter;
import lk.gov.ciaboc.sso.auth.SsoSessions;
import lk.gov.ciaboc.sso.config.SsoProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.oidc.authentication.OidcUserInfoAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.oidc.web.authentication.OidcLogoutAuthenticationSuccessHandler;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.session.HttpSessionEventPublisher;

/**
 * The part applications talk to: standard OpenID Connect, provided by Spring Security. Any application that supports
 * OpenID Connect can be connected; its address book entry is /.well-known/openid-configuration.
 */
@Configuration
class OpenIdConnectConfig {

    /** Claims that describe the sign-in itself rather than the person. */
    private static final Set<String> TOKEN_CLAIMS = Set.of("iss", "aud", "azp", "exp", "iat", "nbf", "jti", "nonce", "sid", "auth_time", "at_hash", "c_hash", "acr", "amr");

    @Bean
    @Order(1)
    SecurityFilterChain openIdConnect(HttpSecurity http, SsoSessions sessions, AccessReader accessReader,
            ApplicationRepository applications, AuditService audit, ApplicationSignOut applicationSignOut) throws Exception {
        OidcLogoutAuthenticationSuccessHandler signedOut = new OidcLogoutAuthenticationSuccessHandler();
        signedOut.setLogoutHandler(applicationSignOut);

        http.oauth2AuthorizationServer(server -> {
            http.securityMatcher(server.getEndpointsMatcher());
            server.oidc(oidc -> oidc
                    .providerConfigurationEndpoint(endpoint -> endpoint.providerConfigurationCustomizer(provider -> provider
                            .scope(OidcScopes.PROFILE).scope(OidcScopes.EMAIL)
                            .claim("claims_supported", List.of("sub", "preferred_username", "name", "email", "roles",
                                    "role_name", "permissions", "sid", "auth_time"))
                            .claim("backchannel_logout_supported", true)
                            .claim("backchannel_logout_session_supported", true)))
                    .userInfoEndpoint(endpoint -> endpoint.userInfoMapper(OpenIdConnectConfig::userInfo))
                    .logoutEndpoint(endpoint -> endpoint
                            .logoutResponseHandler(signedOut)
                            // An unverifiable request must not sign anybody out by itself: ask the person instead.
                            .errorResponseHandler((request, response, error) -> response.sendRedirect("/signed-out"))));
        });
        http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated());
        http.requestCache(cache -> cache.requestCache(new NullRequestCache()));   // the login page gets the address instead
        http.exceptionHandling(errors -> errors.defaultAuthenticationEntryPointFor(
                (request, response, error) -> toLogin(AuthorizeRequests.encodedAddress(request), response),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, AuthorizeRequests.PATH)));
        http.addFilterAfter(SsoSessionFilter.forOpenIdConnect(sessions), SecurityContextHolderFilter.class);
        http.addFilterAfter(new AccessGuardFilter(accessReader, applications, audit), AuthorizationFilter.class);
        return http.build();
    }

    private static void toLogin(String continueTo, HttpServletResponse response) throws IOException {
        response.sendRedirect("/login?continue=" + continueTo);
    }

    /** /userinfo answers with the same facts about the person as the ID token, for applications that read them there. */
    private static OidcUserInfo userInfo(OidcUserInfoAuthenticationContext context) {
        Map<String, Object> claims = new LinkedHashMap<>(
                context.getAuthorization().getToken(OidcIdToken.class).getToken().getClaims());
        claims.keySet().removeAll(TOKEN_CLAIMS);
        return new OidcUserInfo(claims);
    }

    /** The issuer is fixed, so tokens are the same whether an application reached the SSO through its public or internal address. */
    @Bean
    AuthorizationServerSettings authorizationServerSettings(SsoProperties properties) {
        return AuthorizationServerSettings.builder().issuer(properties.url()).build();
    }

    @Bean
    OAuth2AuthorizationService authorizationService(JdbcOperations jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbc, clients);
    }

    @Bean
    JWKSource<SecurityContext> jwkSource(SigningKeys keys) {
        return new ImmutableJWKSet<>(keys.all());
    }

    @Bean
    JwtEncoder jwtEncoder(JWKSource<SecurityContext> jwkSource, SigningKeys keys) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(jwkSource);
        encoder.setJwkSelector(candidates -> keys.newest());
        return encoder;
    }

    @Bean
    JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
    }

    /** Used by the authorization server to match a sign-out request with the browser's SSO session. */
    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}
