package lk.gov.ciaboc.sso.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What is known about a person. Usernames follow the same rule as in the reception application. */
public record AccountDetails(
        @NotBlank(message = "Enter a username")
        @Pattern(regexp = "^[A-Za-z0-9._-]{3,50}$", message = "3–50 characters: letters, numbers, dots, hyphens and underscores only")
        String username,
        @NotBlank(message = "Enter the person's full name") @Size(max = 150, message = "At most 150 characters")
        String fullName,
        @Email(message = "Enter a valid email address") @Size(max = 254, message = "At most 254 characters")
        String email) {

    public AccountDetails {
        username = username == null ? null : username.strip();
        fullName = fullName == null ? null : fullName.strip();
        email = email == null || email.isBlank() ? null : email.strip();
    }
}
