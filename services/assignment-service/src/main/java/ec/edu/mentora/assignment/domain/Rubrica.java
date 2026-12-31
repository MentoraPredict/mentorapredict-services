package ec.edu.mentora.assignment.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Optional rubric of an assignment.
 *
 * <p>The criteria of a rubric must be non-empty and their percentages must add up to exactly
 * 100.00. Violations are rejected with a clear message so the API can answer 400 with the same
 * explanation.
 */
public record Rubrica(UUID id, List<CriterioRubrica> criterios) {

  private static final BigDecimal CIEN = new BigDecimal("100.00");

  public Rubrica {
    if (id == null) {
      throw new IllegalArgumentException("La rúbrica requiere identificador");
    }
    if (criterios == null || criterios.isEmpty()) {
      throw new IllegalArgumentException("La rúbrica debe tener al menos un criterio");
    }
    criterios = List.copyOf(criterios);
    BigDecimal suma = total(criterios);
    if (suma.compareTo(CIEN) != 0) {
      throw new IllegalArgumentException(
          "La rúbrica debe sumar exactamente 100 %; la suma actual es "
              + suma.toPlainString()
              + " %");
    }
  }

  public static Rubrica nueva(UUID id, List<CriterioRubrica> criterios) {
    return new Rubrica(id, criterios);
  }

  public BigDecimal totalPorcentaje() {
    return total(criterios);
  }

  private static BigDecimal total(List<CriterioRubrica> criterios) {
    return criterios.stream()
        .map(CriterioRubrica::porcentaje)
        .reduce(new BigDecimal("0.00"), BigDecimal::add);
  }
}
