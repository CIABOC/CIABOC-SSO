package lk.gov.ciaboc.sso.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A permission as sent by the admin pages. The code is read only when the permission is created. */
public record PermissionForm(
        @NotBlank(message = "Enter a code")
        @Pattern(regexp = "^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)*$", message = "Small letters, numbers, underscores and dots, for example reports.view")
        @Size(max = 80, message = "At most 80 characters")
        String code,
        @NotBlank(message = "Enter a name") @Size(max = 100, message = "At most 100 characters") String name,
        @Size(max = 300, message = "At most 300 characters") String description) {

    public PermissionForm {
        name = name == null ? null : name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
