package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.NivelEducativo;

public interface CrearNivelUseCase {
  NivelEducativo crear(CrearNivelCommand command);
}
