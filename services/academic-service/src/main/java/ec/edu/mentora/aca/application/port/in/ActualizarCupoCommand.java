package ec.edu.mentora.aca.application.port.in;

import java.util.UUID;

public record ActualizarCupoCommand(UUID grupoId, int capacidad, long versionEsperada) {
  public ActualizarCupoCommand {
    if (versionEsperada < 0) {
      throw new IllegalArgumentException("Expected version cannot be negative");
    }
  }
}
