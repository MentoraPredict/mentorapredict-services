package ec.edu.mentora.attendance.application.port.out;

public interface EventoOutboxPort {
  void guardar(OutboxEvent event);
}
