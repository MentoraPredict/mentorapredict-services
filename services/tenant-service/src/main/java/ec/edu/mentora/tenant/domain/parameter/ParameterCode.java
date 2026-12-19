package ec.edu.mentora.tenant.domain.parameter;

import java.util.Optional;

/** The parameters of an institution that keep a history of versions. */
public enum ParameterCode {
  /** How many grading periods the school year has and of which type (HU-TEN-005). */
  GRADING_PERIODS(true);

  private final boolean startsAfterToday;

  ParameterCode(boolean startsAfterToday) {
    this.startsAfterToday = startsAfterToday;
  }

  /**
   * Whether a change has to start after today. The grading periods rule a school year, so they only
   * change for a coming one; other parameters may change from today.
   */
  public boolean startsAfterToday() {
    return startsAfterToday;
  }

  /** The parameter with this code, or empty when the text is not the code of one. */
  public static Optional<ParameterCode> find(String text) {
    for (ParameterCode code : values()) {
      if (code.name().equals(text)) {
        return Optional.of(code);
      }
    }
    return Optional.empty();
  }
}
