package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.NivelEducativo;

public interface ActualizarNivelUseCase {
  NivelEducativo actualizar(ActualizarNivelCommand command);
}
