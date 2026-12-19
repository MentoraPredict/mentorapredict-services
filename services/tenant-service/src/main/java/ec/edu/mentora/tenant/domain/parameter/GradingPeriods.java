package ec.edu.mentora.tenant.domain.parameter;

/**
 * The grading periods of a school year.
 *
 * <p>The count has a technical range that only keeps typing mistakes out. What each kind of
 * institution may choose inside it is decided by the rules of HU-TEN-005, not here.
 *
 * @param count how many periods, from {@value #MIN} to {@value #MAX}
 * @param type how the year is divided
 */
public record GradingPeriods(int count, PeriodType type) implements ParameterValue {
  /** The fewest periods this value accepts. */
  public static final int MIN = 1;

  /** The most periods this value accepts: a technical limit, not a rule of the Ministry. */
  public static final int MAX = 12;

  /** Rejects a count outside the range. */
  public GradingPeriods {
    if (count < MIN || count > MAX) {
      throw new IllegalArgumentException("The periods must be from " + MIN + " to " + MAX);
    }
  }

  @Override
  public ParameterCode code() {
    return ParameterCode.GRADING_PERIODS;
  }
}
