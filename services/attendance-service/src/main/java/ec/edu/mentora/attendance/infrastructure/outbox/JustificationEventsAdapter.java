package ec.edu.mentora.attendance.infrastructure.outbox;

import ec.edu.mentora.attendance.application.port.out.AuditPort;
import ec.edu.mentora.attendance.application.port.out.EventoOutboxPort;
import ec.edu.mentora.attendance.application.port.out.JustificationEventsPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import org.springframework.stereotype.Component;

@Component
class JustificationEventsAdapter implements JustificationEventsPort {
  private final AuditPort audit;
  private final EventoOutboxPort outbox;

  JustificationEventsAdapter(AuditPort audit, EventoOutboxPort outbox) {
    this.audit = audit;
    this.outbox = outbox;
  }

  @Override
  public void audit(AuditPort.AuditEntry entry) {
    audit.record(entry);
  }

  @Override
  public void publish(OutboxEvent event) {
    outbox.guardar(event);
  }
}
