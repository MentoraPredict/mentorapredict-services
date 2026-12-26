package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.CuarentenaRepository;
import ec.edu.mentora.content.domain.Cuarentena;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** In-memory quarantine history repository. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class CuarentenasEnMemoria implements CuarentenaRepository {

  final List<Cuarentena> guardadas = new ArrayList<>();

  @Override
  public void guardar(Cuarentena cuarentena) {
    guardadas.add(cuarentena);
  }

  @Override
  public boolean tieneActiva(UUID contenidoId, UUID archivoId) {
    return guardadas.stream()
        .anyMatch(
            cuarentena ->
                cuarentena.contenidoId().equals(contenidoId)
                    && cuarentena.archivoId().equals(archivoId));
  }
}
