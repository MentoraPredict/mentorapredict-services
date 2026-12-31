package ec.edu.mentora.assignment.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Exact two-decimal normalization shared by scores and rubric weights. */
final class EscalaDecimal {

  private EscalaDecimal() {}

  static BigDecimal dosDecimales(BigDecimal valor, String campo) {
    if (valor == null) {
      throw new IllegalArgumentException("El campo " + campo + " es obligatorio");
    }
    try {
      return valor.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException exception) {
      throw new IllegalArgumentException(
          "El campo " + campo + " admite como máximo dos decimales", exception);
    }
  }
}
