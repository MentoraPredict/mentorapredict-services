package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.ActividadHoraRepository;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases that register and read the hourly activity of a classroom.
 *
 * <p>The registration is an increment of aggregate counters, not a record of a person. The current
 * hour is still open; the batch publishes it once it has closed.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class ActividadAulaService {

  private final AccesoAula acceso;
  private final ActividadHoraRepository actividad;
  private final ClockProvider reloj;

  public ActividadAulaService(
      AccesoAula acceso, ActividadHoraRepository actividad, ClockProvider reloj) {
    this.acceso = acceso;
    this.actividad = actividad;
    this.reloj = reloj;
  }

  /** Adds the counters to the current hour of the classroom. */
  @Transactional
  public ActividadHora registrar(UUID aulaId, ContadoresActividad delta, Actor actor) {
    if (delta.esVacio()) {
      throw new ValidationException(
          "AUL-ACTIVIDAD-VACIA", "At least one activity counter must be greater than zero");
    }
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarYExigirEscrituraActividad(aulaId, actor);
          Instant ahora = reloj.clock().instant();
          Instant hora = ahora.truncatedTo(ChronoUnit.HOURS);
          return actividad.registrar(aulaId, hora, delta, ahora);
        });
  }

  /** Hourly buckets of the classroom inside the optional window. */
  @Transactional(readOnly = true)
  public List<ActividadHora> listar(
      UUID aulaId, @Nullable Instant desde, @Nullable Instant hasta, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarYExigirLecturaActividad(aulaId, actor);
          return actividad.listar(aulaId, desde, hasta);
        });
  }
}
