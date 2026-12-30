package lk.gov.ciaboc.sso.auth;

import java.util.UUID;
import org.springframework.security.core.Authentication;

/**
 * What a sign-in to an application takes along from the SSO session it started in. Travels as text, because the
 * authorization server stores it as JSON and reads only simple types back.
 *
 * @param sid   identifies the SSO session towards applications
 * @param stamp the account's stamp at that moment; if it is another one now, all sessions have been ended since
 */
public record SessionReference(String sid, UUID stamp) {

    public static SessionReference of(Authentication person) {
        String[] parts = ((String) person.getDetails()).split(" ");
        return new SessionReference(parts[0], UUID.fromString(parts[1]));
    }

    @Override
    public String toString() {
        return sid + " " + stamp;
    }
}
