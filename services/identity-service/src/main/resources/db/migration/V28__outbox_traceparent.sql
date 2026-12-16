-- The trace of the request that saved each event, so its publication continues it. The
-- transaction leaves it in app.traceparent; without tracing the column stays empty.
ALTER TABLE idn.account_outbox
  ADD COLUMN traceparent text DEFAULT nullif(current_setting('app.traceparent', true), '');
ALTER TABLE idn.account_invitations
  ADD COLUMN traceparent text DEFAULT nullif(current_setting('app.traceparent', true), '');
ALTER TABLE idn.session_revocation_outbox
  ADD COLUMN traceparent text DEFAULT nullif(current_setting('app.traceparent', true), '');
ALTER TABLE idn.permission_change_outbox
  ADD COLUMN traceparent text DEFAULT nullif(current_setting('app.traceparent', true), '');
