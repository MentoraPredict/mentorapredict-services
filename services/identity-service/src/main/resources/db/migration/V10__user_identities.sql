-- Every user of an institution has an identifier given by identity-service, and the identities
-- external providers know the user by. Only identifiers are stored, no credentials.
--
-- While Keycloak issues the tokens, an account created in it keeps its Keycloak identifier as the
-- user identifier, so tokens, revocations and published events keep meaning the same.

-- Row-level security is forced and the role running this migration works for no institution, so
-- the force is lifted while copying; the migration runs in one transaction.
ALTER TABLE idn.institution_users NO FORCE ROW LEVEL SECURITY;

ALTER TABLE idn.institution_users ADD COLUMN user_id uuid;
UPDATE idn.institution_users SET user_id = keycloak_user_id;
ALTER TABLE idn.institution_users ALTER COLUMN user_id SET NOT NULL;
ALTER TABLE idn.institution_users
    ADD CONSTRAINT institution_users_user_unique UNIQUE (tenant_id, user_id);

CREATE TABLE idn.external_identities (
    tenant_id uuid NOT NULL,
    provider_id uuid NOT NULL,
    subject text NOT NULL CHECK (char_length(subject) BETWEEN 1 AND 255),
    user_id uuid NOT NULL,
    PRIMARY KEY (tenant_id, provider_id, subject),
    UNIQUE (tenant_id, user_id, provider_id),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

INSERT INTO idn.external_identities (tenant_id, provider_id, subject, user_id)
SELECT tenant_id, idn.own_accounts_provider_id(tenant_id), keycloak_user_id::text, user_id
FROM idn.institution_users;

ALTER TABLE idn.institution_users FORCE ROW LEVEL SECURITY;

-- The previous version does not name the new column. This keeps it able to create accounts if it
-- is restored.
CREATE FUNCTION idn.default_user_id() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
    BEGIN
        NEW.user_id := coalesce(NEW.user_id, NEW.keycloak_user_id);
        RETURN NEW;
    END
    $$;

CREATE TRIGGER institution_users_default_user_id
    BEFORE INSERT ON idn.institution_users
    FOR EACH ROW EXECUTE FUNCTION idn.default_user_id();

-- Revocations belong to the user, not to the account in one provider.
ALTER TABLE idn.session_revocations
    DROP CONSTRAINT session_revocations_tenant_id_user_id_fkey,
    ADD CONSTRAINT session_revocations_user_fkey
        FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id);

ALTER TABLE idn.external_identities ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.external_identities FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.external_identities
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.external_identities TO idn_app;
