package ec.edu.mentora.attendance.application.port.out;

public interface JustificationEventsPort {
  void audit(AuditPort.AuditEntry entry);

  void publish(OutboxEvent event);
}
