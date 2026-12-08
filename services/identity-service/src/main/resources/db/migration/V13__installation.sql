-- The identifier of the only institution of this installation. It is generated here, once, and the
-- application can only read it: accounts, tokens, events and every tenant_id refer to it, so a
-- backup of this database must keep it. The table has no tenant_id because it is what names it.
CREATE TABLE idn.installation (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    institution_id uuid NOT NULL DEFAULT gen_random_uuid()
);

INSERT INTO idn.installation DEFAULT VALUES;

GRANT SELECT ON idn.installation TO idn_app;
