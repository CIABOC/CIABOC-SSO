package lk.gov.ciaboc.sso.application;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

/** An application that signs people in through this SSO. The SSO's own admin pages are the built-in one, "sso". */
@Entity
@Table(name = "application")
@DynamicUpdate
public class ConnectedApplication {

    /** Client id of the built-in entry for the SSO itself. */
    public static final String SSO = "sso";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String clientId;
    private String name;
    private String description;
    private String icon;

    @Enumerated(EnumType.STRING)
    private ClientType clientType;

    private String clientSecretHash;
    private String launchUrl;

    @ElementCollection
    @CollectionTable(name = "application_redirect_uri", joinColumns = @JoinColumn(name = "application_id"))
    @Column(name = "uri")
    private Set<String> redirectUris = new TreeSet<>();

    @ElementCollection
    @CollectionTable(name = "application_sign_out_uri", joinColumns = @JoinColumn(name = "application_id"))
    @Column(name = "uri")
    private Set<String> signOutUris = new TreeSet<>();

    private String backchannelLogoutUrl;
    private boolean enabled = true;
    private boolean builtIn;
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private long version;

    protected ConnectedApplication() {
    }

    public ConnectedApplication(String clientId, ClientType clientType, Instant now) {
        this.clientId = clientId;
        this.clientType = clientType;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void describe(String name, String description, String icon, Instant now) {
        this.name = name;
        this.description = description;
        this.icon = icon;
        this.updatedAt = now;
    }

    public void connect(String launchUrl, Collection<String> redirectUris, Collection<String> signOutUris,
            String backchannelLogoutUrl, Instant now) {
        this.launchUrl = launchUrl;
        this.redirectUris.retainAll(redirectUris);
        this.redirectUris.addAll(redirectUris);
        this.signOutUris.retainAll(signOutUris);
        this.signOutUris.addAll(signOutUris);
        this.backchannelLogoutUrl = backchannelLogoutUrl;
        this.updatedAt = now;
    }

    public void setClientSecretHash(String clientSecretHash, Instant now) {
        this.clientSecretHash = clientSecretHash;
        this.updatedAt = now;
    }

    public void setEnabled(boolean enabled, Instant now) {
        this.enabled = enabled;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getClientId() {
        return clientId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getIcon() {
        return icon;
    }

    public ClientType getClientType() {
        return clientType;
    }

    public String getClientSecretHash() {
        return clientSecretHash;
    }

    public String getLaunchUrl() {
        return launchUrl;
    }

    public Set<String> getRedirectUris() {
        return redirectUris;
    }

    public Set<String> getSignOutUris() {
        return signOutUris;
    }

    public String getBackchannelLogoutUrl() {
        return backchannelLogoutUrl;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
