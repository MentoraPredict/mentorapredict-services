package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.MiembroAula;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Output port for the members of a classroom. */
public interface MiembroAulaRepository {

  /** Finds the member including withdrawn rows, or empty when the person never joined. */
  Optional<MiembroAula> find(UUID aulaId, UUID usuarioId);

  /** Active members of the classroom, ordered by role and display name. */
  List<MiembroAula> listarActivos(UUID aulaId);

  /**
   * Inserts the member or reactivates it when it had been withdrawn.
   *
   * @return {@code true} when the row changed, {@code false} when it was already active
   */
  boolean matricular(MiembroAula miembro);

  /**
   * Marks an active member as withdrawn.
   *
   * @return {@code true} when this call changed the state
   */
  boolean retirar(UUID aulaId, UUID usuarioId, Instant momento);

  /** Whether the user is an active member of the classroom. */
  boolean esMiembroActivo(UUID aulaId, UUID usuarioId);

  /** Whether the user is a current representative of an active student of the classroom. */
  boolean esRepresentanteDeMiembro(UUID aulaId, UUID representanteId);
}
