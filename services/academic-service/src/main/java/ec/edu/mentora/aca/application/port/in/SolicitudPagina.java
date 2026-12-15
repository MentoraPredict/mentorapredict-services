package ec.edu.mentora.aca.application.port.in;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Internal keyset request; the cursor is not an external token. */
public record SolicitudPagina(int tamano, Optional<UUID> despuesDe) {
  public static final int PREDETERMINADO = 50;
  public static final int MAXIMO = 200;

  public SolicitudPagina {
    Objects.requireNonNull(despuesDe, "Cursor is required");
    if (tamano < 0 || tamano > MAXIMO) {
      throw new IllegalArgumentException("Page size must be between 0 and 200");
    }
    if (tamano == 0) {
      tamano = PREDETERMINADO;
    }
  }
}
