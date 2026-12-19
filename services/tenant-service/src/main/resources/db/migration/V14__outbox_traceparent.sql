-- The trace of the request that saved each event, so its publication continues it. The
-- transaction leaves it in app.traceparent; without tracing the column stays empty.
ALTER TABLE ten.event_outbox
  ADD COLUMN traceparent text DEFAULT nullif(current_setting('app.traceparent', true), '');
