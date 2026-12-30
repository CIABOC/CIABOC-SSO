package lk.gov.ciaboc.sso.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lk.gov.ciaboc.sso.web.Problem;

/** What the admin pages send to connect an application or to change one. The client id and type are fixed afterwards. */
public record ApplicationForm(
        @NotBlank(message = "Enter a client ID")
        @Pattern(regexp = "^[a-z0-9][a-z0-9-]{1,58}[a-z0-9]$", message = "3–60 characters: small letters, numbers and hyphens")
        String clientId,
        @NotNull(message = "Choose the kind of application") ClientType clientType,
        @NotBlank(message = "Enter a name") @Size(max = 100, message = "At most 100 characters") String name,
        @Size(max = 300, message = "At most 300 characters") String description,
        @NotBlank(message = "Choose an icon") @Pattern(regexp = "^[a-z0-9-]{1,40}$", message = "Choose an icon") String icon,
        String launchUrl,
        List<String> redirectUris,
        List<String> signOutUris,
        String backchannelLogoutUrl) {

    public ApplicationForm {
        clientId = clientId == null ? null : clientId.strip();
        name = name == null ? null : name.strip();
        description = blankToNull(description);
        launchUrl = blankToNull(launchUrl);
        redirectUris = clean(redirectUris);
        signOutUris = clean(signOutUris);
        backchannelLogoutUrl = blankToNull(backchannelLogoutUrl);
    }

    /** The addresses decide where sign-ins are delivered, so they are checked strictly. */
    public void checkAddresses() {
        if (redirectUris.isEmpty()) {
            throw Problem.field("redirectUris", "Enter at least one sign-in address");
        }
        check("redirectUris", redirectUris);
        check("signOutUris", signOutUris);
        check("launchUrl", launchUrl == null ? List.of() : List.of(launchUrl));
        check("backchannelLogoutUrl", backchannelLogoutUrl == null ? List.of() : List.of(backchannelLogoutUrl));
    }

    private static void check(String field, List<String> addresses) {
        for (String address : addresses) {
            if (!isWebAddress(address)) {
                throw Problem.field(field, "\"" + address + "\" is not a complete web address (http:// or https://, without #)");
            }
        }
    }

    /** Only http and https: other schemes, such as "javascript:", would run code when somebody opens the portal tile. */
    static boolean isWebAddress(String address) {
        try {
            URI uri = new URI(address);
            return address.length() <= 500 && uri.getHost() != null && uri.getUserInfo() == null && uri.getFragment() == null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    private static List<String> clean(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        if (values != null) {
            values.stream().map(ApplicationForm::blankToNull).filter(value -> value != null).forEach(result::add);
        }
        return List.copyOf(result);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
