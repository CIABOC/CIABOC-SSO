package lk.gov.ciaboc.sso.auth;

/** Permission codes of the built-in application "sso" (created in V2__sso_roles.sql). */
public final class SsoPermission {

    public static final String VIEW_ACCOUNTS = "accounts.view";
    public static final String MANAGE_ACCOUNTS = "accounts.manage";
    public static final String MANAGE_APPLICATIONS = "applications.manage";
    public static final String VIEW_AUDIT = "audit.view";
    public static final String MANAGE_ADMINISTRATORS = "administrators.manage";

    private SsoPermission() {
    }
}
