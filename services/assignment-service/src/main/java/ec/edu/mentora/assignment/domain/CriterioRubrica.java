package ec.edu.mentora.assignment.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/** One weighted criterion of a rubric. Its percentage weight must be between 0.01 and 100.00. */
public record CriterioRubrica(UUID id, String descripcion, BigDecimal porcentaje) {

  private static final BigDecimal CIEN = new BigDecimal("100.00");
  private static final int MAX_DESCRIPCION = 500;

  public CriterioRubrica {
    if (id == null) {
      throw new IllegalArgumentException("El criterio de rúbrica requiere identificador");
    }
    if (descripcion == null) {
      throw new IllegalArgumentException("La descripción del criterio es obligatoria");
    }
    String limpia = descripcion.trim();
    if (limpia.isEmpty() || limpia.length() > MAX_DESCRIPCION) {
      throw new IllegalArgumentException(
          "La descripción del criterio es obligatoria y admite hasta "
              + MAX_DESCRIPCION
              + " caracteres");
    }
    descripcion = limpia;
    porcentaje = EscalaDecimal.dosDecimales(porcentaje, "porcentaje");
    if (porcentaje.compareTo(BigDecimal.ZERO) <= 0 || porcentaje.compareTo(CIEN) > 0) {
      throw new IllegalArgumentException(
          "El porcentaje del criterio debe estar entre 0.01 y 100.00");
    }
  }

  /** Percentage with the canonical two-decimal scale. */
  public BigDecimal porcentajeNormalizado() {
    return porcentaje.setScale(2, RoundingMode.UNNECESSARY);
  }
}
