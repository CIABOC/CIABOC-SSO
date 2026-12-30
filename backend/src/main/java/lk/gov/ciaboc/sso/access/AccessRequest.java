package lk.gov.ciaboc.sso.access;

import jakarta.validation.constraints.NotNull;
import java.util.Set;
import java.util.UUID;

/** One line of the account form: an application, the role in it, and permissions on top of that role. */
public record AccessRequest(
        @NotNull UUID applicationId,
        @NotNull(message = "Choose a role") UUID roleId,
        Set<UUID> extraPermissionIds) {

    public AccessRequest {
        extraPermissionIds = extraPermissionIds == null ? Set.of() : Set.copyOf(extraPermissionIds);
    }
}
