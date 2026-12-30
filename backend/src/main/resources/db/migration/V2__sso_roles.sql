-- The SSO manages access to itself the same way as to any other application: it is the built-in
-- application "sso", with its own permissions and roles.

INSERT INTO application (id, client_id, name, description, icon, client_type, enabled, built_in, created_at, updated_at)
VALUES (gen_random_uuid(), 'sso', 'CIABOC SSO', 'Accounts, access and connected applications',
        'shield-check', 'WEB', true, true, now(), now());

INSERT INTO app_permission (id, application_id, code, name, description, sort_order)
SELECT gen_random_uuid(), a.id, p.code, p.name, p.description, p.sort_order
FROM application a
CROSS JOIN (VALUES
    ('accounts.view',         'View accounts',         'See accounts and what each person can open', 10),
    ('accounts.manage',       'Manage accounts',       'Create accounts, reset passwords, and decide which applications and roles each person has', 20),
    ('applications.manage',   'Manage applications',   'Connect applications and define their roles and permissions', 30),
    ('audit.view',            'View the activity log', 'See who signed in and who changed what', 40),
    ('administrators.manage', 'Manage administrators', 'Give or remove access to this SSO, and change administrator accounts', 50)
) AS p (code, name, description, sort_order)
WHERE a.client_id = 'sso';

INSERT INTO app_role (id, application_id, code, name, description, system_role, sort_order)
SELECT gen_random_uuid(), a.id, r.code, r.name, r.description, r.system_role, r.sort_order
FROM application a
CROSS JOIN (VALUES
    ('ADMINISTRATOR',   'Administrator',   'Full control of accounts, applications, roles and other administrators', true,  10),
    ('ACCOUNT_MANAGER', 'Account Manager', 'Creates accounts and gives people access to applications',              false, 20),
    ('AUDITOR',         'Auditor',         'Sees accounts and the activity log, changes nothing',                   false, 30)
) AS r (code, name, description, system_role, sort_order)
WHERE a.client_id = 'sso';

INSERT INTO app_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM app_role r
JOIN application a    ON a.id = r.application_id AND a.client_id = 'sso'
JOIN app_permission p ON p.application_id = a.id
WHERE r.code = 'ADMINISTRATOR'
   OR (r.code = 'ACCOUNT_MANAGER' AND p.code IN ('accounts.view', 'accounts.manage'))
   OR (r.code = 'AUDITOR'         AND p.code IN ('accounts.view', 'audit.view'));
