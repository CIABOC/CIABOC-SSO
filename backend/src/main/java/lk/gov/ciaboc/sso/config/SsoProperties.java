package lk.gov.ciaboc.sso.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Settings under {@code sso.*} in application.yml. A missing or unusable value stops the start with a clear message. */
@Validated
@ConfigurationProperties("sso")
public record SsoProperties(
        @NotBlank @Pattern(regexp = "https?://[^/?#\\s]+", message = "SSO_URL must look like https://sso.example.lk:9443 (no path)")
        String url,
        @NotBlank(message = "SSO_SECRET_KEY is not set") @Size(min = 32, message = "SSO_SECRET_KEY must be a random value of at least 32 characters")
        String secretKey,
        @NotNull ZoneId timeZone,
        @NotNull Duration maxSession,
        @NotNull @Valid SignIn signIn,
        @NotNull Admin admin,
        @NotNull Reception reception) {

    public SsoProperties {
        url = url == null ? null : url.strip().replaceAll("/+$", "");
    }

    /** True when people reach the SSO over https; its cookies are then sent over https only. */
    public boolean https() {
        return url.startsWith("https://");
    }

    public record SignIn(@Min(1) int maxAttempts, @NotNull Duration lockDuration, @Min(1) int maxFailuresPerAddress) {
    }

    public record Admin(String username, String password, String fullName, boolean reset) {
    }

    public record Reception(String url, String backendUrl, String clientSecret) {
    }
}
