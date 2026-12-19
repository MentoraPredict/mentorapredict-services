package ec.edu.mentora.aud.application.port.out;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.integrity.ChainBreak;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The chain of records of the current institution. Records are only added, never changed. */
public interface AuditRecordStore {

  /** Adds the entry at the end of the chain. False when its id was already stored. */
  boolean append(AuditEntry entry);

  /** Newest first; {@code cursor} is the {@code nextCursor} of the previous page. */
  Page<AuditRecord> list(RecordFilter filter, int limit, @Nullable String cursor);

  Optional<AuditRecord> find(UUID recordId);

  /** The first record from that number on that does not match the chain, if any. */
  Optional<ChainBreak> firstBreak(long fromNumber);

  /** The number of the last record, or zero when there are none. */
  long lastNumber();

  /** The hash of the record with that number, in hexadecimal. */
  Optional<String> hashOf(long number);
}
