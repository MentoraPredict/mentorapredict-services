package ec.edu.mentora.assignment.application.port.out;

import java.util.Optional;
import java.util.UUID;

/** Output port of the idempotency ledger of the ASG API. */
public interface IdempotenciaRepository {

  /**
   * Reserves the key for the operation.
   *
   * @return the resource stored by a previous request with the same key, or empty when this call
   *     reserved the key and the caller must execute the operation
   */
  Optional<UUID> reservar(String clave, String operacion, UUID recursoId);
}
