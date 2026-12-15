package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.application.PersonaResumen;

public interface RegistrarPersonaUseCase {
  PersonaResumen crear(byte[] datosCifrados);
}
