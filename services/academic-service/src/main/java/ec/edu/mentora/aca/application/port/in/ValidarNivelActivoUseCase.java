package ec.edu.mentora.aca.application.port.in;

import java.util.UUID;

/** Checks that an education level is active for course management. */
public interface ValidarNivelActivoUseCase {
  void validar(UUID nivelId);
}
