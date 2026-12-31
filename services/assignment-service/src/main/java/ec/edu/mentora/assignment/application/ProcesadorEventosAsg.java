package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.EventoInboxPort;
import ec.edu.mentora.assignment.application.port.out.ProyeccionRepository;
import ec.edu.mentora.assignment.domain.AulaProyectada;
import ec.edu.mentora.assignment.domain.UnidadProyectada;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies the AUL projections that ASG consumes.
 *
 * <p>Every handler is idempotent by envelope event identifier through the inbox table.
 */
@SuppressWarnings("checkstyle:ParameterNumber")
@Service
public class ProcesadorEventosAsg {

  private final EventoInboxPort inbox;
  private final ProyeccionRepository proyecciones;

  public ProcesadorEventosAsg(EventoInboxPort inbox, ProyeccionRepository proyecciones) {
    this.inbox = inbox;
    this.proyecciones = proyecciones;
  }

  /** Projects {@code UnidadPublicada} from {@code mp.aul.unidad.v1}. */
  @Transactional
  public void procesarUnidadPublicada(
      UUID eventoId,
      UUID tenantId,
      UUID unidadId,
      UUID aulaId,
      String titulo,
      int orden,
      Instant publicadaEn) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          proyecciones.guardarUnidad(
              new UnidadProyectada(unidadId, aulaId, titulo, orden, publicadaEn));
        });
  }

  /** Projects {@code AulaCreada} from {@code mp.aul.aula.v1}. */
  @Transactional
  public void procesarAulaCreada(
      UUID eventoId, UUID tenantId, UUID aulaId, UUID docenteId, String nombre, String estado) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          proyecciones.guardarAula(new AulaProyectada(aulaId, docenteId, nombre, estado));
        });
  }

  /** Projects {@code AulaCerrada} from {@code mp.aul.aula.v1}. */
  @Transactional
  public void procesarAulaCerrada(UUID eventoId, UUID tenantId, UUID aulaId, Instant cerradaEn) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          proyecciones.marcarAulaCerrada(aulaId, cerradaEn);
        });
  }
}
