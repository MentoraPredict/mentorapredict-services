package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.domain.Cuarentena;
import java.util.UUID;

/** Output port of the quarantine history. */
public interface CuarentenaRepository {

  void guardar(Cuarentena cuarentena);

  /** True when an active quarantine for the same content and file already exists. */
  boolean tieneActiva(UUID contenidoId, UUID archivoId);
}
