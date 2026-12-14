\set ON_ERROR_STOP on
-- Application role only; caller selects an existing tenant-scoped table.
BEGIN READ ONLY;
SELECT set_config('app.tenant_id', '', true);
SELECT 1 / ((count(*) = 0)::integer) AS no_context_hidden FROM :"table_name";
SELECT set_config('app.tenant_id', :'tenant', true);
SELECT count(*) AS visible_rows,
       1 / ((count(*) FILTER (WHERE tenant_id <> :'tenant'::uuid) = 0)::integer)
         AS other_tenants_hidden
FROM :"table_name";
ROLLBACK;
