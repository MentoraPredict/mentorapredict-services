package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.RolInstitucional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record FiltroPersonas(
    @Nullable UUID id,
    @Nullable RolInstitucional rol,
    @Nullable EstadoPersona estado,
    int pagina,
    int tamano) {
  public FiltroPersonas {
    if (pagina < 0 || tamano < 1 || tamano > 100) {
      throw new IllegalArgumentException("Invalid pagination parameters");
    }
    Math.multiplyExact(pagina, tamano);
  }

  public int offset() {
    return Math.multiplyExact(pagina, tamano);
  }
}
