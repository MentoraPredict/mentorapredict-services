package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.ActividadCalendario;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Output port for the calendar of the classrooms. */
public interface CalendarioRepository {

  /** Inserts the calendar entry of the current tenant. */
  void save(ActividadCalendario actividad);

  /** Finds a calendar entry of the classroom, or empty when it belongs to another one. */
  Optional<ActividadCalendario> find(UUID aulaId, UUID actividadId);

  /** Entries of one classroom inside the optional time window, ordered by start time. */
  List<ActividadCalendario> listarPorAula(
      UUID aulaId, @Nullable Instant desde, @Nullable Instant hasta);

  /** Entries of several classrooms inside the optional time window, ordered by start time. */
  List<ActividadCalendario> listarPorAulas(
      Collection<UUID> aulaIds, @Nullable Instant desde, @Nullable Instant hasta);
}
