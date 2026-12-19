package ec.edu.mentora.tenant.domain.parameter;

/** How a school year is divided into grading periods. */
public enum PeriodType {
  /** Two months each. */
  BIMESTRAL,
  /** Three terms. */
  TRIMESTRAL,
  /** Two terms. */
  QUIMESTRAL,
  /** Any other way, such as four periods. */
  OTRO
}
