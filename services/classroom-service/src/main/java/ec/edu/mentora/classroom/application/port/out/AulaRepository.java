package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.Aula;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Output port for the persistence of classrooms. */
public interface AulaRepository {

  /** Inserts the classroom of the current tenant. */
  void save(Aula aula);

  /** Finds the classroom of the current tenant, or empty when it belongs to another institution. */
  Optional<Aula> findById(UUID id);

  /**
   * Finds and locks the classroom for the rest of the transaction.
   *
   * <p>A close and a membership change take this lock first, so a member can never be added after
   * the classroom was closed by a concurrent request.
   */
  Optional<Aula> findByIdForUpdate(UUID id);

  /** Finds the classroom by the natural key that identifies it inside an institution. */
  Optional<Aula> findByNaturalKey(int anioLectivo, UUID paraleloId, UUID asignaturaId);

  /**
   * Closes the classroom only when it is still active.
   *
   * @return {@code true} when this call changed the state
   */
  boolean cerrar(UUID id, Instant momento);

  /** Classrooms of an optional school year, optionally restricted to one titular teacher. */
  List<Aula> listar(@Nullable Integer anioLectivo, @Nullable UUID docenteId);

  /**
   * Identifiers of the classrooms the actor can see: every classroom for an administrator, the ones
   * it teaches, and the ones where it is an active member or the representative of one.
   */
  List<UUID> listarIdsVisibles(UUID actorId, boolean administrador);
}
