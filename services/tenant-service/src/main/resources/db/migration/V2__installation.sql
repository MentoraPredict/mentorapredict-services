-- The identifier of the only institution of this installation. identity-service generates it and
-- publishes it; this service copies it here once, so a restart does not depend on Valkey. The table
-- has no tenant_id because it is what names the tenant. The application can read it and write it
-- once: the primary key keeps it a single row and nothing updates or removes it.
CREATE TABLE ten.installation (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    institution_id uuid NOT NULL
);

GRANT SELECT, INSERT ON ten.installation TO ten_app;
