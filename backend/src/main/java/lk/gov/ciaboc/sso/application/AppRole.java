package lk.gov.ciaboc.sso.application;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A named set of permissions inside one application, for example "Receptionist". */
@Entity
@Table(name = "app_role")
public class AppRole {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ConnectedApplication application;

    private String code;
    private String name;
    private String description;
    private boolean systemRole;
    private int sortOrder;

    @ManyToMany
    @JoinTable(name = "app_role_permission", joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<AppPermission> permissions = new HashSet<>();

    protected AppRole() {
    }

    public AppRole(ConnectedApplication application, String code, int sortOrder) {
        this.application = application;
        this.code = code;
        this.sortOrder = sortOrder;
    }

    public void define(String name, String description, Collection<AppPermission> permissions) {
        this.name = name;
        this.description = description;
        this.permissions.retainAll(permissions);
        this.permissions.addAll(permissions);
    }

    public UUID getId() {
        return id;
    }

    public ConnectedApplication getApplication() {
        return application;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    /** A system role cannot be changed or deleted. */
    public boolean isSystemRole() {
        return systemRole;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Set<AppPermission> getPermissions() {
        return permissions;
    }
}
