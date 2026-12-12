package ec.edu.mentora.aud.application.port.in;

import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.domain.record.AuditEntry;

/** Takes records into the chain: the ones services publish and the ones derived from events. */
public interface IngestionUseCase {

  /** What happened to what was offered. */
  enum IngestResult {
    /** Added to the chain. */
    STORED,
    /** Its id was already stored; nothing changed. */
    DUPLICATE,
    /** Not accepted, and counted. */
    REJECTED,
    /** Not something the audit trail records. */
    IGNORED
  }

  /** Stores an entry in the chain of its institution. */
  IngestResult ingest(AuditEntry entry);

  /** Stores the entry that the business event stands for, when there is a translator for it. */
  IngestResult ingest(BusinessEvent event);

  /** Counts a message that could not be read. It keeps the reason, never the message. */
  void reject(String source, String reason);
}
