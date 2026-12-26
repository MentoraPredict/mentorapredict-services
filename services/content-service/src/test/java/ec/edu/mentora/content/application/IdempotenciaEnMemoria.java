package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.IdempotenciaRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory idempotency ledger with the same reserve-or-return contract as the adapter. */
final class IdempotenciaEnMemoria implements IdempotenciaRepository {

  private final Map<String, UUID> reservas = new LinkedHashMap<>();

  @Override
  public Optional<UUID> reservar(String clave, String operacion, UUID recursoId) {
    String llave = operacion + "|" + clave;
    UUID existente = reservas.get(llave);
    if (existente != null) {
      return Optional.of(existente);
    }
    reservas.put(llave, recursoId);
    return Optional.empty();
  }
}
