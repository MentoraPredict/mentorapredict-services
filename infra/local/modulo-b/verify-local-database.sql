\set ON_ERROR_STOP on
-- Run as the local database administrator with -v app_role=<role>.
SELECT current_database() AS database, current_user AS inspected_by,
       pg_get_userbyid(datdba) AS database_owner
FROM pg_database WHERE datname = current_database();

SELECT rolname, rolcanlogin, rolsuper, rolcreatedb, rolcreaterole,
       rolreplication, rolbypassrls
FROM pg_roles WHERE rolname IN (:'app_role', :'migrator_role') ORDER BY rolname;

SELECT member_role.rolname AS member, parent_role.rolname AS inherited_role
FROM pg_auth_members m JOIN pg_roles member_role ON member_role.oid = m.member
JOIN pg_roles parent_role ON parent_role.oid = m.roleid
WHERE member_role.rolname IN (:'app_role', :'migrator_role');

SELECT n.nspname AS schema, pg_get_userbyid(n.nspowner) AS owner,
       has_schema_privilege(:'app_role', n.oid, 'USAGE') AS app_usage,
       has_schema_privilege(:'app_role', n.oid, 'CREATE') AS app_create
FROM pg_namespace n WHERE n.nspname IN ('public', 'idn') ORDER BY 1;

SELECT n.nspname AS schema, c.relname AS table_name,
       pg_get_userbyid(c.relowner) AS owner, c.relrowsecurity AS rls,
       c.relforcerowsecurity AS force_rls,
       has_table_privilege(:'app_role', c.oid, 'SELECT') AS can_select,
       has_table_privilege(:'app_role', c.oid, 'INSERT') AS can_insert,
       has_table_privilege(:'app_role', c.oid, 'UPDATE') AS can_update,
       has_table_privilege(:'app_role', c.oid, 'DELETE') AS can_delete,
       has_table_privilege(:'app_role', c.oid, 'TRUNCATE') AS can_truncate
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname IN ('public', 'idn') AND c.relkind IN ('r', 'p')
ORDER BY 1, 2;

SELECT table_schema, table_name, column_name, privilege_type
FROM information_schema.column_privileges
WHERE grantee = :'app_role' AND table_schema IN ('public', 'idn')
ORDER BY 1, 2, 3, 4;

SELECT schemaname, tablename, policyname, roles, cmd, qual, with_check
FROM pg_policies WHERE schemaname IN ('public', 'idn') ORDER BY 1, 2, 3;

SELECT n.nspname AS schema, p.proname AS function, p.prosecdef AS security_definer,
       pg_get_userbyid(p.proowner) AS owner,
       has_function_privilege(:'app_role', p.oid, 'EXECUTE') AS app_execute,
       p.proconfig AS function_settings
FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname IN ('public', 'idn') AND p.prosecdef ORDER BY 1, 2;

SELECT installed_rank, version, description, type, success
FROM public.flyway_schema_history ORDER BY installed_rank;
