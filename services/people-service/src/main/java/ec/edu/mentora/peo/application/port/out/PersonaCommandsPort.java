package ec.edu.mentora.peo.application.port.out;

import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.Persona;
import java.util.UUID;

public interface PersonaCommandsPort {
  void crear(Persona persona);

  boolean actualizarDatos(UUID personaId, DatosPersonalesCifrados datos);
}
