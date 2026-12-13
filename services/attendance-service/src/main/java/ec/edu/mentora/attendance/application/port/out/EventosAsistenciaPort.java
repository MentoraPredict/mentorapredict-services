package ec.edu.mentora.attendance.application.port.out;

public interface EventosAsistenciaPort {
  void audit(AuditPort.AuditEntry entry);

  void publish(OutboxEvent event);
}
