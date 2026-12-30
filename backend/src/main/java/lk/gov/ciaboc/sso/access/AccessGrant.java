package lk.gov.ciaboc.sso.access;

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
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lk.gov.ciaboc.sso.account.Account;
import lk.gov.ciaboc.sso.application.AppPermission;
import lk.gov.ciaboc.sso.application.AppRole;
import lk.gov.ciaboc.sso.application.ConnectedApplication;

/** "This person may open this application, with this role" - plus any permissions given on top of the role. */
@Entity
@Table(name = "access_grant")
public class AccessGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ConnectedApplication application;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private AppRole role;

    @ManyToMany
    @JoinTable(name = "access_grant_permission", joinColumns = @JoinColumn(name = "grant_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<AppPermission> extraPermissions = new HashSet<>();

    private Instant createdAt;
    private Instant updatedAt;

    protected AccessGrant() {
    }

    public AccessGrant(Account account, AppRole role, Collection<AppPermission> extraPermissions, Instant now) {
        this.account = account;
        this.application = role.getApplication();
        this.role = role;
        this.extraPermissions.addAll(extraPermissions);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void change(AppRole role, Collection<AppPermission> extraPermissions, Instant now) {
        this.role = role;
        this.extraPermissions.retainAll(extraPermissions);
        this.extraPermissions.addAll(extraPermissions);
        this.updatedAt = now;
    }

    public ConnectedApplication getApplication() {
        return application;
    }

    public AppRole getRole() {
        return role;
    }

    public Set<AppPermission> getExtraPermissions() {
        return extraPermissions;
    }
}
