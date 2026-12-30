package lk.gov.ciaboc.sso.auth;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.AuthenticatedPrincipal;

/**
 * The person behind the current request, read from the database on every request, so that a disabled account or a
 * changed role takes effect immediately.
 *
 * @param permissions what they may do in the SSO's own admin pages (empty for most people)
 * @param session what applications are told about this SSO session, and how to notice that it was ended
 */
public record CurrentAccount(UUID id, String username, String fullName, boolean mustChangePassword, String roleName,
        Set<String> permissions, Instant signedInAt, SessionReference session) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return id.toString();
    }

    public String sid() {
        return session.sid();
    }

    public boolean may(String permission) {
        return permissions.contains(permission);
    }
}
