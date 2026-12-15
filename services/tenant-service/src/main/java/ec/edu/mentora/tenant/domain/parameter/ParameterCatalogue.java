package ec.edu.mentora.tenant.domain.parameter;

import java.time.LocalDate;

/** The value each parameter has from the day the institution is installed. */
public final class ParameterCatalogue {
  /**
   * The day the first version of every parameter starts. It is far in the past on purpose: the
   * initial value applies to any date a consumer asks for, so no query about an old fact fails
   * because the installation is newer than the fact.
   */
  public static final LocalDate ORIGIN = LocalDate.of(2000, 1, 1);

  private ParameterCatalogue() {}

  /** The value a new institution has; three terms for the grading periods. */
  public static ParameterValue initial(ParameterCode code) {
    return switch (code) {
      case GRADING_PERIODS -> new GradingPeriods(3, PeriodType.TRIMESTRAL);
    };
  }
}
