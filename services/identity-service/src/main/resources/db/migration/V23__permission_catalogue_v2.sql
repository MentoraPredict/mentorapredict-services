-- Permission catalogue v2 (libs/contracts/identity/permissions-v2.md). The 15 codes of v1 that no
-- longer exist are replaced by the codes of v2 in the custom roles that hold them. Without this, a
-- role could not be read any more, because every code of a role must belong to the catalogue.

-- Row-level security is forced and the role running this migration works for no institution, so
-- the force is lifted while rewriting; the migration runs in one transaction.
ALTER TABLE idn.custom_role_permissions NO FORCE ROW LEVEL SECURITY;

INSERT INTO idn.custom_role_permissions (tenant_id, role_id, permission)
SELECT p.tenant_id, p.role_id, renamed.new_code
FROM idn.custom_role_permissions p
JOIN (VALUES
    ('idn.role.manage', 'idn.role.create'),
    ('idn.role.manage', 'idn.role.update'),
    ('idn.role.manage', 'idn.role.delete'),
    ('idn.access-method.manage', 'idn.access-method.create'),
    ('idn.access-method.manage', 'idn.access-method.update'),
    ('idn.access-method.manage', 'idn.access-method.delete'),
    ('tnt.institution.read', 'ten.institution.read'),
    ('tnt.institution.manage', 'ten.institution.update'),
    ('peo.person.manage', 'peo.person.create'),
    ('peo.person.manage', 'peo.person.update'),
    ('peo.person.manage', 'peo.person.delete'),
    ('grd.grade.record', 'grd.grade.create'),
    ('grd.grade.record', 'grd.grade.update'),
    ('att.attendance.record', 'att.attendance.create'),
    ('att.attendance.record', 'att.attendance.update')
) AS renamed (old_code, new_code) ON renamed.old_code = p.permission
ON CONFLICT DO NOTHING;

DELETE FROM idn.custom_role_permissions
WHERE permission IN (
    'idn.role.manage',
    'idn.access-method.manage',
    'tnt.institution.read',
    'tnt.institution.manage',
    'peo.person.manage',
    'grd.grade.record',
    'att.attendance.record'
);

ALTER TABLE idn.custom_role_permissions FORCE ROW LEVEL SECURITY;
