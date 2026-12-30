package lk.gov.ciaboc.sso.audit;

/** Everything the activity log records. The names are stored; the pages translate them into words. */
public enum AuditAction {
    SIGN_IN,
    SIGN_IN_FAILED,
    ACCOUNT_LOCKED,
    SIGN_OUT,
    PASSWORD_CHANGED,
    APPLICATION_SIGN_IN,
    APPLICATION_DENIED,

    ACCOUNT_CREATED,
    ACCOUNT_CHANGED,
    ACCOUNT_ENABLED,
    ACCOUNT_DISABLED,
    ACCOUNT_UNLOCKED,
    ACCOUNT_SIGNED_OUT,
    PASSWORD_RESET,
    ACCESS_CHANGED,

    APPLICATION_CREATED,
    APPLICATION_CHANGED,
    APPLICATION_ENABLED,
    APPLICATION_DISABLED,
    APPLICATION_DELETED,
    CLIENT_SECRET_CHANGED,
    ROLE_CREATED,
    ROLE_CHANGED,
    ROLE_DELETED,
    PERMISSION_CREATED,
    PERMISSION_CHANGED,
    PERMISSION_DELETED,

    /** An application could not be told that somebody signed out, for 24 hours. */
    SIGN_OUT_UNDELIVERED
}
