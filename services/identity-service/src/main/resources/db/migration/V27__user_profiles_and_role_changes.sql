-- The name and the photo identity-service keeps of a user, for the list of users of the
-- institution. This is personal data: it is isolated like the rest and never written to the history
-- or to the logs. Keycloak accounts also leave here the user name they were linked with.
CREATE TABLE idn.user_profiles (
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    username text CHECK (char_length(username) BETWEEN 1 AND 255),
    first_name text CHECK (char_length(first_name) BETWEEN 1 AND 60),
    second_name text CHECK (char_length(second_name) BETWEEN 1 AND 60),
    surname text CHECK (char_length(surname) BETWEEN 1 AND 60),
    picture text CHECK (char_length(picture) BETWEEN 1 AND 200000),
    PRIMARY KEY (tenant_id, user_id),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

ALTER TABLE idn.user_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.user_profiles FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.user_profiles
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON idn.user_profiles TO idn_app;

-- Custom roles can now be changed and deleted.
GRANT UPDATE (name), DELETE ON idn.custom_roles TO idn_app;
GRANT DELETE ON idn.custom_role_permissions TO idn_app;

-- A change to what a custom role is belongs to no user. Only such a change may leave the user out.
ALTER TABLE idn.permission_change_outbox ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE idn.permission_change_outbox
    ADD CONSTRAINT permission_change_of_a_user_or_a_role
    CHECK (user_id IS NOT NULL OR role LIKE 'CUSTOM:%');

-- The access methods have a history of their own.
ALTER TABLE idn.history_entries DROP CONSTRAINT history_entries_subject_type_check;
ALTER TABLE idn.history_entries
    ADD CONSTRAINT history_entries_subject_type_check
    CHECK (subject_type IN ('KEYCLOAK_CONFIGURATION', 'USER', 'ACCESS_PROVIDER'));
