package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import java.util.UUID;

public interface RegistrarPersonaUseCase {
  UUID registrar(DatosPersonalesCifrados datos);
}
