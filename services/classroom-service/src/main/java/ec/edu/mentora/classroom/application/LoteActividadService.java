package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.ActividadHoraRepository;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Hourly batch that publishes one activity event per classroom and closed hour.
 *
 * <p>Clicks of the current hour keep incrementing the open bucket; the batch never publishes it.
 * The tenants are discovered through a routing table that carries identifiers only, because the
 * forced row-level security of the activity table hides it while no tenant is set.
 */
@Service
public class LoteActividadService {

  private final ActividadHoraRepository actividad;
  private final PublicadorActividad publicador;
  private final ClockProvider reloj;

  public LoteActividadService(
      ActividadHoraRepository actividad, PublicadorActividad publicador, ClockProvider reloj) {
    this.actividad = actividad;
    this.publicador = publicador;
    this.reloj = reloj;
  }

  /**
   * Publishes every closed bucket of every known tenant.
   *
   * @return the number of buckets published by this call
   */
  public int publicarAhora() {
    Instant limite = reloj.clock().instant().truncatedTo(ChronoUnit.HOURS);
    int publicadas = 0;
    for (UUID tenantId : actividad.tenantsConActividad()) {
      publicadas += publicarTenant(tenantId, limite);
    }
    return publicadas;
  }

  private int publicarTenant(UUID tenantId, Instant limite) {
    return ContextoSolicitud.enTenant(
        tenantId,
        () -> {
          List<ActividadHora> pendientes = actividad.pendientes(limite);
          for (ActividadHora bucket : pendientes) {
            publicador.publicar(tenantId, bucket);
          }
          return pendientes.size();
        });
  }
}
