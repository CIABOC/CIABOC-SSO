package lk.gov.ciaboc.sso.account;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

/**
 * One person who can sign in. Accounts are switched off, never deleted, so the activity log stays readable.
 *
 * <p>{@code @DynamicUpdate}: only changed columns are written. The failed sign-in counter is updated directly in
 * the database (see SignInAttempts), and saving an edited name must not overwrite it with an old value.
 */
@Entity
@Table(name = "account")
@DynamicUpdate
public class Account {

    /** Sent to applications as "sub". Never changes, even when the username does. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String username;
    private String fullName;
    private String email;
    private String passwordHash;
    private boolean mustChangePassword;
    private boolean enabled = true;
    private UUID securityStamp = UUID.randomUUID();
    private int failedSignIns;
    private Instant lockedUntil;
    private Instant lastSignInAt;
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private long version;

    protected Account() {
    }

    public Account(String username, String fullName, String email, Instant now) {
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void rename(String username, String fullName, String email, Instant now) {
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.updatedAt = now;
    }

    /** Sets a new password and ends every SSO session of this account. */
    public void changePassword(String passwordHash, boolean temporary, Instant now) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = temporary;
        this.updatedAt = now;
        endSessions();
    }

    public void setEnabled(boolean enabled, Instant now) {
        this.enabled = enabled;
        this.updatedAt = now;
        endSessions();
    }

    /** Every SSO session carries the stamp it started with; a session with an old stamp is refused. */
    public void endSessions() {
        this.securityStamp = UUID.randomUUID();
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public UUID getSecurityStamp() {
        return securityStamp;
    }

    public int getFailedSignIns() {
        return failedSignIns;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastSignInAt() {
        return lastSignInAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
