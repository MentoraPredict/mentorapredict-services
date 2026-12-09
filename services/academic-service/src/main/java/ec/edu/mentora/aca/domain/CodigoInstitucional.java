package ec.edu.mentora.aca.domain;

import java.util.Locale;
import java.util.Objects;

/** Normalized institutional code, unique within its tenant and catalog scope. */
public record CodigoInstitucional(String valor) {
  public CodigoInstitucional {
    Objects.requireNonNull(valor, "Institutional code is required");
    valor = valor.strip().toUpperCase(Locale.ROOT);
    if (valor.isBlank()) {
      throw new ExcepcionDominioAcademico("Institutional code is required");
    }
  }
}
