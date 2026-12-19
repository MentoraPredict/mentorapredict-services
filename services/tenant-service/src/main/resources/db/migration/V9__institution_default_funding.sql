-- An institution starts as a public school (FISCAL), the most common, and its administrator changes
-- it if it is another. The ones installed before this had no funding. The migration runs without a
-- tenant, and the policy of the table is forced for its owner too, so the force is lifted for this
-- statement only (the migration is one transaction).
ALTER TABLE ten.institution NO FORCE ROW LEVEL SECURITY;

UPDATE ten.institution SET funding = 'FISCAL' WHERE funding IS NULL;

ALTER TABLE ten.institution FORCE ROW LEVEL SECURITY;
