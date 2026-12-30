package lk.gov.ciaboc.sso.oidc;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.access.AccessReader;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.account.AccountRepository;
import lk.gov.ciaboc.sso.audit.AuditAction;
import lk.gov.ciaboc.sso.audit.AuditService;
import lk.gov.ciaboc.sso.auth.SessionReference;
import lk.gov.ciaboc.sso.signout.SignOutService;
import lk.gov.ciaboc.sso.web.Times;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts the person's name, role and permissions into the tokens an application receives - only those for that
 * application. Everything is checked once more here, in case it has changed since the browser left the SSO.
 */
@Component
class AccessClaims implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private final AccessReader accessReader;
    private final AccountRepository accounts;
    private final AuditService audit;
    private final SignOutService signOut;
    private final JdbcClient jdbc;
    private final Clock clock;

    AccessClaims(AccessReader accessReader, AccountRepository accounts, AuditService audit, SignOutService signOut,
            JdbcClient jdbc, Clock clock) {
        this.accessReader = accessReader;
        this.accounts = accounts;
        this.audit = audit;
        this.signOut = signOut;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void customize(JwtEncodingContext context) {
        signOut.beginSignIn();
        Authentication person = context.getPrincipal();
        SessionReference session = SessionReference.of(person);
        Account account = accounts.findById(UUID.fromString(person.getName()))
                .filter(found -> found.getSecurityStamp().equals(session.stamp()))
                .orElseThrow(() -> refused("All sessions of this person were ended a moment ago"));
        AccessReader.Access access = accessReader.find(account.getId(), context.getRegisteredClient().getClientId())
                .orElseThrow(() -> refused("This person may no longer open this application"));

        // ArrayList and Date on purpose: claims are stored as JSON with their type, and only a few types may be read back.
        context.getClaims()
                .claim("preferred_username", account.getUsername())
                .claim("name", account.getFullName())
                .claim("roles", new ArrayList<>(List.of(access.roleCode())))
                .claim("role_name", access.roleName())
                .claim("permissions", new ArrayList<>(access.permissions()));
        if (account.getEmail() != null && context.getAuthorizedScopes().contains(OidcScopes.EMAIL)) {
            context.getClaims().claim("email", account.getEmail());
        }
        if (OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue())) {
            context.getClaims().claim("sid", session.sid()).claim("auth_time", Date.from(signedInAt(person)));
            remember(account, access, session.sid());
        }
    }

    private static OAuth2AuthenticationException refused(String reason) {
        return new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.INVALID_GRANT, reason, null));
    }

    /** Remembers that this SSO session is now signed in to the application, so signing out can reach it. */
    private void remember(Account account, AccessReader.Access access, String sid) {
        jdbc.sql("""
                        INSERT INTO application_session (sid, application_id, account_id, signed_in_at)
                        VALUES (:sid, :application, :account, :now)
                        ON CONFLICT (sid, application_id) DO UPDATE SET signed_in_at = excluded.signed_in_at
                        """)
                .param("sid", sid).param("application", access.applicationId()).param("account", account.getId())
                .param("now", Times.param(clock.instant())).update();
        audit.entry(AuditAction.APPLICATION_SIGN_IN).by(account.getId(), account.getFullName()).about(account)
                .in(access.applicationId(), access.applicationName()).detail("As " + access.roleName()).write();
    }

    private static Instant signedInAt(Authentication person) {
        return person.getAuthorities().stream()
                .filter(FactorGrantedAuthority.class::isInstance)
                .map(authority -> ((FactorGrantedAuthority) authority).getIssuedAt())
                .findFirst().orElseThrow();
    }
}
