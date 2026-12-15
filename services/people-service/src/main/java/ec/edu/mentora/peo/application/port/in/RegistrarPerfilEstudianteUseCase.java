package ec.edu.mentora.peo.application.port.in;

import java.util.UUID;

public interface RegistrarPerfilEstudianteUseCase {
  void registrar(UUID personaId, String codigoInstitucional);
}
