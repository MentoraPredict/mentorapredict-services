package ec.edu.mentora.aca.infrastructure.grpc;

import java.util.Optional;
import java.util.UUID;

/** Implementations must authenticate tokens and bind format, tenant, query, filters and last ID. */
public interface CursoresAcademicosGrpc {
  String emitir(UUID tenant, String consulta, Optional<UUID> filtro, UUID ultimo);

  UUID verificar(String token, UUID tenant, String consulta, Optional<UUID> filtro);
}
