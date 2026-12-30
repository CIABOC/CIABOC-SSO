package lk.gov.ciaboc.sso.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

/** A role as sent by the admin pages. The code is read only when the role is created. */
public record RoleForm(
        @NotBlank(message = "Enter a code")
        @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,49}$", message = "Capital letters, numbers and underscores, for example FRONT_DESK")
        String code,
        @NotBlank(message = "Enter a name") @Size(max = 100, message = "At most 100 characters") String name,
        @Size(max = 300, message = "At most 300 characters") String description,
        Set<UUID> permissionIds) {

    public RoleForm {
        name = name == null ? null : name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
        permissionIds = permissionIds == null ? Set.of() : Set.copyOf(permissionIds);
    }
}
