package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Output port of the hourly aggregate of classroom activity. */
public interface ActividadHoraRepository {

  /**
   * Adds the counters to the bucket of the hour.
   *
   * @return the aggregate after the increment
   */
  ActividadHora registrar(UUID aulaId, Instant hora, ContadoresActividad delta, Instant ahora);

  /** Buckets of the classroom inside the optional time window, ordered by hour. */
  List<ActividadHora> listar(UUID aulaId, @Nullable Instant desde, @Nullable Instant hasta);

  /** Tenants with at least one registered bucket. The table carries identifiers only. */
  List<UUID> tenantsConActividad();

  /** Buckets closed before the given instant and not published yet, of the current tenant. */
  List<ActividadHora> pendientes(Instant antesDe);

  /** Marks the bucket as published. A second call is a no-op. */
  void marcarPublicada(UUID aulaId, Instant hora);
}
