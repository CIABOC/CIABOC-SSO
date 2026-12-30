package lk.gov.ciaboc.sso.application;

/** How an application proves who it is when it collects a sign-in. */
public enum ClientType {
    /** Has its own server, which keeps a client secret. */
    WEB,
    /** Runs only in the browser or on a phone, where no secret can be kept. Protected by PKCE alone. */
    PUBLIC
}
