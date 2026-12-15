package ec.edu.mentora.peo.application.port.in;

import java.util.UUID;

public interface RegistrarPerfilDocenteUseCase {
  void registrar(UUID personaId, String codigoInstitucional);
}
