package lk.gov.ciaboc.sso.oidc;

import java.time.Duration;
import java.util.UUID;
import lk.gov.ciaboc.sso.application.ApplicationRepository;
import lk.gov.ciaboc.sso.application.ClientType;
import lk.gov.ciaboc.sso.application.ConnectedApplication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Shows the connected applications to Spring's authorization server in the form it expects. */
@Component
class ApplicationClients implements RegisteredClientRepository {

    private final ApplicationRepository applications;

    ApplicationClients(ApplicationRepository applications) {
        this.applications = applications;
    }

    @Override
    @Transactional(readOnly = true)
    public RegisteredClient findByClientId(String clientId) {
        return applications.findByClientId(clientId).map(ApplicationClients::toClient).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public RegisteredClient findById(String id) {
        return applications.findById(UUID.fromString(id)).map(ApplicationClients::toClient).orElse(null);
    }

    @Override
    public void save(RegisteredClient registeredClient) {
        throw new UnsupportedOperationException("Applications are changed in the admin pages");
    }

    private static RegisteredClient toClient(ConnectedApplication application) {
        if (application.isBuiltIn() || application.getRedirectUris().isEmpty()) {
            return null;    // the SSO itself does not sign in through OpenID Connect
        }
        RegisteredClient.Builder client = RegisteredClient.withId(application.getId().toString())
                .clientId(application.getClientId())
                .clientName(application.getName())
                .clientIdIssuedAt(application.getCreatedAt())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUris(uris -> uris.addAll(application.getRedirectUris()))
                .postLogoutRedirectUris(uris -> uris.addAll(application.getSignOutUris()))
                .scope(OidcScopes.OPENID)
                .scope(OidcScopes.PROFILE)
                .scope(OidcScopes.EMAIL)
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(false).build())
                .tokenSettings(TokenSettings.builder()
                        .authorizationCodeTimeToLive(Duration.ofMinutes(1))
                        .accessTokenTimeToLive(Duration.ofMinutes(10))
                        .idTokenSignatureAlgorithm(SignatureAlgorithm.RS256)
                        .build());
        if (application.getClientType() == ClientType.PUBLIC) {
            client.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
        } else {
            client.clientSecret(application.getClientSecretHash())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        }
        return client.build();
    }
}
