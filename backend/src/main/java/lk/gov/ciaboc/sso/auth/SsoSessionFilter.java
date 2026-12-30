package lk.gov.ciaboc.sso.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Recognises the signed-in person from the SSO session and hands them to Spring Security, for this request only. */
public class SsoSessionFilter extends OncePerRequestFilter {

    /** Held by everyone who has finished signing in, that is, has replaced their temporary password. */
    public static final String READY = "ACCOUNT_READY";

    private final SsoSessions sessions;
    private final Function<CurrentAccount, Authentication> authentication;

    private SsoSessionFilter(SsoSessions sessions, Function<CurrentAccount, Authentication> authentication) {
        this.sessions = sessions;
        this.authentication = authentication;
    }

    /** For the JSON API: the authorities are the SSO permissions. */
    public static SsoSessionFilter forApi(SsoSessions sessions) {
        return new SsoSessionFilter(sessions, account -> {
            List<GrantedAuthority> authorities = new ArrayList<>();
            if (!account.mustChangePassword()) {
                authorities.add(new SimpleGrantedAuthority(READY));
                account.permissions().forEach(code -> authorities.add(new SimpleGrantedAuthority(code)));
            }
            return UsernamePasswordAuthenticationToken.authenticated(account, null, authorities);
        });
    }

    /**
     * For the OpenID Connect endpoints. The authorization server stores this object as JSON next to the tokens, so it
     * holds plain values only: the account id, the time of the sign-in, and the {@link SessionReference}.
     */
    public static SsoSessionFilter forOpenIdConnect(SsoSessions sessions) {
        return new SsoSessionFilter(sessions, account -> {
            var token = UsernamePasswordAuthenticationToken.authenticated(account.getName(), null,
                    List.of(FactorGrantedAuthority.withAuthority(FactorGrantedAuthority.PASSWORD_AUTHORITY)
                            .issuedAt(account.signedInAt()).build()));
            token.setDetails(account.session().toString());
            return token;
        });
    }

    /** The person recognised by this filter earlier in the same request, or null. */
    public static CurrentAccount currentAccount(HttpServletRequest request) {
        return (CurrentAccount) request.getAttribute(CurrentAccount.class.getName());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        sessions.current(request).ifPresent(account -> {
            request.setAttribute(CurrentAccount.class.getName(), account);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication.apply(account));
            SecurityContextHolder.setContext(context);
        });
        chain.doFilter(request, response);
    }
}
