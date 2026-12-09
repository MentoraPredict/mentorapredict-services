package ec.edu.mentora.classroom.application.port.out;

import java.util.Optional;
import java.util.UUID;

/** Output port of the idempotency ledger of the classroom API. */
public interface IdempotenciaRepository {

  /**
   * Reserves the key for the operation.
   *
   * @return the resource stored by a previous request with the same key, or empty when this call
   *     reserved the key and the caller must create the resource
   */
  Optional<UUID> reservar(String clave, String operacion, UUID recursoId);
}
