-- The accounts identity-service keeps itself are one more access method. An institution has at most
-- one provider of that kind.
ALTER TABLE idn.access_providers DROP CONSTRAINT access_providers_kind_check;
ALTER TABLE idn.access_providers ADD CONSTRAINT access_providers_kind_check
    CHECK (kind IN ('LOCAL', 'KEYCLOAK', 'OIDC', 'SAML', 'ACTIVE_DIRECTORY'));

CREATE UNIQUE INDEX access_providers_one_local
    ON idn.access_providers (tenant_id)
    WHERE kind = 'LOCAL';
