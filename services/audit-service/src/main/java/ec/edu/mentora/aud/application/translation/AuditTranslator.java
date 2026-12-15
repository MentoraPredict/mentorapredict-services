package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;

/**
 * Turns one type of business event into the entry that the audit trail keeps. Supporting a new
 * event means adding a translator; nothing else in the service changes.
 */
public interface AuditTranslator {

  /** The CloudEvent type this translator reads. */
  String eventType();

  /**
   * Turns the event into the entry that records it.
   *
   * @throws IllegalArgumentException when the data of the event is not what its contract says
   */
  AuditEntry translate(BusinessEvent event);
}
