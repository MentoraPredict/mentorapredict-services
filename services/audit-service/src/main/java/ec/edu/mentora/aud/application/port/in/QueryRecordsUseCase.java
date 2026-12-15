package ec.edu.mentora.aud.application.port.in;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads the records of the current institution. Every query is itself recorded as an access. */
public interface QueryRecordsUseCase {

  /** Newest first. {@code cursor} is the {@code nextCursor} of the previous page. */
  Page<AuditRecord> list(UUID callerId, RecordFilter filter, int limit, @Nullable String cursor);

  /** The record, or empty when the institution has none with that id. */
  Optional<AuditRecord> read(UUID callerId, UUID recordId);
}
