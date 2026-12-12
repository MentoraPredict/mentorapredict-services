package ec.edu.mentora.tenant.domain.parameter;

import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Reason;
import java.time.LocalDate;
import java.util.stream.Stream;

/**
 * What an institution may choose as grading periods (HU-TEN-005). An ordinary public school works
 * by terms: three periods. Any other may choose from {@value #MIN} to {@value #MAX}; the minimum is
 * the one of the regulation and the maximum only keeps typing mistakes out.
 */
public final class GradingPeriodsRules {
  /** The periods of an ordinary public school. */
  public static final int ORDINARY_PUBLIC = 3;

  /** The fewest periods any institution may have. */
  public static final int MIN = 2;

  /** The most periods any institution may have: a technical limit, not a rule of the Ministry. */
  public static final int MAX = GradingPeriods.MAX;

  private GradingPeriodsRules() {}

  /** Whether the institution may have this number of periods. */
  public static Reason check(GradingPeriods periods, Classification classification) {
    if (classification.funding() == null) {
      return Reason.FUNDING_NOT_REGISTERED;
    }
    int count = periods.count();
    if (classification.publicOrdinary()) {
      return count == ORDINARY_PUBLIC ? Reason.ALLOWED : Reason.PERIODS_MUST_BE_THREE;
    }
    return count >= MIN && count <= MAX ? Reason.ALLOWED : Reason.PERIODS_OUT_OF_RANGE;
  }

  /**
   * Whether the classification is an ordinary public school while a version that is in force today
   * or starts later has another number of periods: the classification would contradict them.
   */
  public static boolean contradicts(
      Classification classification, ParameterHistory history, LocalDate today) {
    if (!classification.publicOrdinary()) {
      return false;
    }
    return Stream.concat(history.at(today).stream(), history.startingAfter(today).stream())
        .map(dated -> dated.version().value())
        .anyMatch(
            value -> value instanceof GradingPeriods periods && periods.count() != ORDINARY_PUBLIC);
  }
}
