package lk.gov.ciaboc.sso.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.application.ApplicationForm;
import lk.gov.ciaboc.sso.application.ApplicationService;
import lk.gov.ciaboc.sso.application.PermissionForm;
import lk.gov.ciaboc.sso.application.RoleForm;
import lk.gov.ciaboc.sso.auth.CurrentAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Connected applications, and the roles and permissions inside each of them. */
@RestController
@RequestMapping("/api/admin")
class ApplicationAdminController {

    private final ApplicationService service;
    private final ApplicationQueries queries;

    ApplicationAdminController(ApplicationService service, ApplicationQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    record StatusRequest(@NotNull(message = "Say whether the application is switched on") Boolean enabled) {
    }

    record ClientSecret(String clientSecret) {
    }

    /** For the account form, so it is also open to people who may not change applications. */
    @GetMapping("/catalog")
    List<ApplicationQueries.CatalogEntry> catalog() {
        return queries.catalog();
    }

    @GetMapping("/applications")
    List<ApplicationQueries.ApplicationSummary> list() {
        return queries.list();
    }

    @GetMapping("/applications/{id}")
    ApplicationQueries.ApplicationDetails one(@PathVariable UUID id) {
        return queries.one(id);
    }

    @GetMapping("/applications/{id}/people")
    List<ApplicationQueries.PersonView> people(@PathVariable UUID id) {
        return queries.people(id);
    }

    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    ApplicationService.NewApplication create(@Valid @RequestBody ApplicationForm form, @AuthenticationPrincipal CurrentAccount me) {
        return service.create(form, me);
    }

    @PutMapping("/applications/{id}")
    ApplicationQueries.ApplicationDetails update(@PathVariable UUID id, @Valid @RequestBody ApplicationForm form,
            @AuthenticationPrincipal CurrentAccount me) {
        service.update(id, form, me);
        return queries.one(id);
    }

    @PostMapping("/applications/{id}/status")
    ApplicationQueries.ApplicationDetails setEnabled(@PathVariable UUID id, @Valid @RequestBody StatusRequest body,
            @AuthenticationPrincipal CurrentAccount me) {
        service.setEnabled(id, body.enabled(), me);
        return queries.one(id);
    }

    @PostMapping("/applications/{id}/secret")
    ClientSecret changeSecret(@PathVariable UUID id, @AuthenticationPrincipal CurrentAccount me) {
        return new ClientSecret(service.changeSecret(id, me));
    }

    @DeleteMapping("/applications/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, @AuthenticationPrincipal CurrentAccount me) {
        service.delete(id, me);
    }

    @PostMapping("/applications/{id}/permissions")
    ApplicationQueries.ApplicationDetails createPermission(@PathVariable UUID id, @Valid @RequestBody PermissionForm form,
            @AuthenticationPrincipal CurrentAccount me) {
        service.createPermission(id, form, me);
        return queries.one(id);
    }

    @PutMapping("/applications/{id}/permissions/{permissionId}")
    ApplicationQueries.ApplicationDetails updatePermission(@PathVariable UUID id, @PathVariable UUID permissionId,
            @Valid @RequestBody PermissionForm form, @AuthenticationPrincipal CurrentAccount me) {
        service.updatePermission(id, permissionId, form, me);
        return queries.one(id);
    }

    @DeleteMapping("/applications/{id}/permissions/{permissionId}")
    ApplicationQueries.ApplicationDetails deletePermission(@PathVariable UUID id, @PathVariable UUID permissionId,
            @AuthenticationPrincipal CurrentAccount me) {
        service.deletePermission(id, permissionId, me);
        return queries.one(id);
    }

    @PostMapping("/applications/{id}/roles")
    ApplicationQueries.ApplicationDetails createRole(@PathVariable UUID id, @Valid @RequestBody RoleForm form,
            @AuthenticationPrincipal CurrentAccount me) {
        service.createRole(id, form, me);
        return queries.one(id);
    }

    @PutMapping("/applications/{id}/roles/{roleId}")
    ApplicationQueries.ApplicationDetails updateRole(@PathVariable UUID id, @PathVariable UUID roleId,
            @Valid @RequestBody RoleForm form, @AuthenticationPrincipal CurrentAccount me) {
        service.updateRole(id, roleId, form, me);
        return queries.one(id);
    }

    @DeleteMapping("/applications/{id}/roles/{roleId}")
    ApplicationQueries.ApplicationDetails deleteRole(@PathVariable UUID id, @PathVariable UUID roleId,
            @AuthenticationPrincipal CurrentAccount me) {
        service.deleteRole(id, roleId, me);
        return queries.one(id);
    }
}
