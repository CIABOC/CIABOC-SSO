-- CIABOC SSO: accounts, connected applications, access, sign-in sessions and the audit trail.
-- Flyway owns this schema. Never edit a migration that has already run; add a new one.

-- ------------------------------------------------------------------ people
CREATE TABLE account (
    id                    uuid         PRIMARY KEY,          -- the "sub" every application receives; never changes
    username              varchar(50)  NOT NULL,
    full_name             varchar(150) NOT NULL,
    email                 varchar(254),
    password_hash         varchar(100) NOT NULL,
    must_change_password  boolean      NOT NULL DEFAULT true,
    enabled               boolean      NOT NULL DEFAULT true,
    -- Every SSO session remembers this value. Changing it ends all of the account's sessions at once.
    security_stamp        uuid         NOT NULL,
    failed_sign_ins       integer      NOT NULL DEFAULT 0,
    locked_until          timestamptz,
    last_sign_in_at       timestamptz,
    created_at            timestamptz  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    version               bigint       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_account_username ON account (lower(username));
CREATE UNIQUE INDEX ux_account_email    ON account (lower(email)) WHERE email IS NOT NULL;

-- ------------------------------------------------------------------ connected applications
CREATE TABLE application (
    id                      uuid         PRIMARY KEY,
    client_id               varchar(60)  NOT NULL,
    name                    varchar(100) NOT NULL,
    description             varchar(300),
    icon                    varchar(40)  NOT NULL,
    client_type             varchar(20)  NOT NULL CHECK (client_type IN ('WEB', 'PUBLIC')),
    client_secret_hash      varchar(100),                    -- WEB applications only
    launch_url              varchar(500),                    -- where the portal tile leads
    backchannel_logout_url  varchar(500),                    -- told when a person signs out or loses access
    backchannel_ok_at       timestamptz,
    backchannel_error_at    timestamptz,
    backchannel_error       varchar(300),
    enabled                 boolean      NOT NULL DEFAULT true,
    built_in                boolean      NOT NULL DEFAULT false,   -- the SSO itself
    created_at              timestamptz  NOT NULL,
    updated_at              timestamptz  NOT NULL,
    version                 bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_application_client_id UNIQUE (client_id)
);

CREATE TABLE application_redirect_uri (
    application_id  uuid         NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    uri             varchar(500) NOT NULL,
    PRIMARY KEY (application_id, uri)
);

CREATE TABLE application_sign_out_uri (
    application_id  uuid         NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    uri             varchar(500) NOT NULL,
    PRIMARY KEY (application_id, uri)
);

-- What can be done inside an application, and the roles that bundle those permissions.
CREATE TABLE app_permission (
    id              uuid         PRIMARY KEY,
    application_id  uuid         NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    code            varchar(80)  NOT NULL,                   -- the application checks this; never changes
    name            varchar(100) NOT NULL,
    description     varchar(300),
    sort_order      integer      NOT NULL DEFAULT 0,
    CONSTRAINT ux_app_permission_code UNIQUE (application_id, code)
);

CREATE TABLE app_role (
    id              uuid         PRIMARY KEY,
    application_id  uuid         NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    code            varchar(50)  NOT NULL,                   -- sent to the application; never changes
    name            varchar(100) NOT NULL,
    description     varchar(300),
    system_role     boolean      NOT NULL DEFAULT false,     -- cannot be changed or deleted
    sort_order      integer      NOT NULL DEFAULT 0,
    CONSTRAINT ux_app_role_code UNIQUE (application_id, code),
    CONSTRAINT ux_app_role_application UNIQUE (id, application_id)
);

CREATE TABLE app_role_permission (
    role_id        uuid NOT NULL REFERENCES app_role (id) ON DELETE CASCADE,
    permission_id  uuid NOT NULL REFERENCES app_permission (id),
    PRIMARY KEY (role_id, permission_id)
);
CREATE INDEX ix_app_role_permission_permission ON app_role_permission (permission_id);

-- ------------------------------------------------------------------ who may open what
-- One role per person per application, plus optional extra permissions on top of that role.
CREATE TABLE access_grant (
    id              uuid        PRIMARY KEY,
    account_id      uuid        NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    application_id  uuid        NOT NULL REFERENCES application (id),
    role_id         uuid        NOT NULL,
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CONSTRAINT ux_access_grant UNIQUE (account_id, application_id),
    -- the role must be one of that application's own roles
    CONSTRAINT fk_access_grant_role FOREIGN KEY (role_id, application_id) REFERENCES app_role (id, application_id)
);
CREATE INDEX ix_access_grant_application ON access_grant (application_id);
CREATE INDEX ix_access_grant_role ON access_grant (role_id);

CREATE TABLE access_grant_permission (
    grant_id       uuid NOT NULL REFERENCES access_grant (id) ON DELETE CASCADE,
    permission_id  uuid NOT NULL REFERENCES app_permission (id),
    PRIMARY KEY (grant_id, permission_id)
);
CREATE INDEX ix_access_grant_permission_permission ON access_grant_permission (permission_id);

-- ------------------------------------------------------------------ sign-in sessions
-- Which applications each SSO session has signed in to, so that signing out reaches all of them.
CREATE TABLE application_session (
    sid             varchar(64) NOT NULL,                    -- hash of the SSO session id, as sent to applications
    application_id  uuid        NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    account_id      uuid        NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    signed_in_at    timestamptz NOT NULL,
    PRIMARY KEY (sid, application_id)
);
CREATE INDEX ix_application_session_account ON application_session (account_id, application_id);

-- "This person has signed out" messages waiting to be delivered to applications. Deleted once delivered.
CREATE TABLE sign_out_notice (
    id               uuid        PRIMARY KEY,
    application_id   uuid        NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    account_id       uuid        NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    sid              varchar(64),                            -- null = every session of the account
    created_at       timestamptz NOT NULL,
    next_attempt_at  timestamptz NOT NULL,
    attempts         integer     NOT NULL DEFAULT 0
);
CREATE INDEX ix_sign_out_notice_next ON sign_out_notice (next_attempt_at);

-- OpenID Connect authorizations. Table layout is defined by Spring Security's authorization server.
CREATE TABLE oauth2_authorization (
    id                             varchar(100) PRIMARY KEY,
    registered_client_id           varchar(100) NOT NULL,
    principal_name                 varchar(200) NOT NULL,
    authorization_grant_type       varchar(100) NOT NULL,
    authorized_scopes              varchar(1000),
    attributes                     text,
    state                          varchar(500),
    authorization_code_value       text,
    authorization_code_issued_at   timestamptz,
    authorization_code_expires_at  timestamptz,
    authorization_code_metadata    text,
    access_token_value             text,
    access_token_issued_at         timestamptz,
    access_token_expires_at        timestamptz,
    access_token_metadata          text,
    access_token_type              varchar(100),
    access_token_scopes            varchar(1000),
    oidc_id_token_value            text,
    oidc_id_token_issued_at        timestamptz,
    oidc_id_token_expires_at       timestamptz,
    oidc_id_token_metadata         text,
    refresh_token_value            text,
    refresh_token_issued_at        timestamptz,
    refresh_token_expires_at       timestamptz,
    refresh_token_metadata         text,
    user_code_value                text,
    user_code_issued_at            timestamptz,
    user_code_expires_at           timestamptz,
    user_code_metadata             text,
    device_code_value              text,
    device_code_issued_at          timestamptz,
    device_code_expires_at         timestamptz,
    device_code_metadata           text
);
-- Hash indexes: tokens are looked up by exact value and are too long for a normal index.
CREATE INDEX ix_oauth2_authorization_code         ON oauth2_authorization USING hash (authorization_code_value);
CREATE INDEX ix_oauth2_authorization_access_token ON oauth2_authorization USING hash (access_token_value);
CREATE INDEX ix_oauth2_authorization_id_token     ON oauth2_authorization USING hash (oidc_id_token_value);

-- Keys that sign tokens. The private key is encrypted with SSO_SECRET_KEY before it is stored.
CREATE TABLE signing_key (
    id             varchar(64) PRIMARY KEY,                  -- the "kid" in every token
    encrypted_key  text        NOT NULL,
    created_at     timestamptz NOT NULL
);

-- First-run steps that must happen once only (see FirstRunSetup).
CREATE TABLE setup_step (
    name     varchar(60) PRIMARY KEY,
    done_at  timestamptz NOT NULL
);

-- ------------------------------------------------------------------ audit trail
-- Names are copied in, so an entry still reads correctly after somebody is renamed.
CREATE TABLE audit_event (
    id                bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at       timestamptz  NOT NULL,
    action            varchar(40)  NOT NULL,
    actor_id          uuid,                                  -- who did it (null: nobody signed in, or the system)
    actor_name        varchar(150),
    account_id        uuid,                                  -- whose account it is about
    account_name      varchar(150),
    application_id    uuid,
    application_name  varchar(100),
    detail            varchar(1000),
    ip_address        varchar(45)
);
CREATE INDEX ix_audit_event_time    ON audit_event (occurred_at DESC);
CREATE INDEX ix_audit_event_account ON audit_event (account_id, occurred_at DESC);
CREATE INDEX ix_audit_event_action  ON audit_event (action, occurred_at DESC);

CREATE FUNCTION audit_event_is_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_event entries cannot be changed or deleted';
END $$;
CREATE TRIGGER audit_event_append_only BEFORE UPDATE OR DELETE ON audit_event
    FOR EACH ROW EXECUTE FUNCTION audit_event_is_append_only();
