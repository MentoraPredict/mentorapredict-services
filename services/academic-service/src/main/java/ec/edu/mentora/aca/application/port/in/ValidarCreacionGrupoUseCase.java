package ec.edu.mentora.aca.application.port.in;

import java.util.UUID;

/** Ensures the tenant's period and course permit a new academic group. */
public interface ValidarCreacionGrupoUseCase {
  void validar(UUID periodoId, UUID cursoId);
}
