package ec.edu.mentora.tenant.domain.parameter;

import java.time.LocalDate;

/** What decides whether a new version of a parameter can be added. */
public final class ParameterRules {

  /** Why a version can or cannot be added. */
  public enum Reason {
    /** The version can be added. */
    ALLOWED,
    /** It would start before today, which would change what already happened. */
    VALID_FROM_IN_THE_PAST,
    /** It does not start after the newest version, so the history would not stay in line. */
    VALID_FROM_NOT_AFTER_LATEST
  }

  /**
   * The answer of the rules.
   *
   * @param reason whether the version can be added or why not
   */
  public record Verdict(Reason reason) {

    /** Whether the version may be added. */
    public boolean allowed() {
      return reason == Reason.ALLOWED;
    }
  }

  private ParameterRules() {}

  /**
   * Decides whether a version that starts on {@code validFrom} can be added to the history.
   *
   * @param history the versions of the parameter as they are now
   * @param validFrom the first day of the new version
   * @param today today in the time zone of the institution
   */
  public static Verdict check(ParameterHistory history, LocalDate validFrom, LocalDate today) {
    if (validFrom.isBefore(today)) {
      return new Verdict(Reason.VALID_FROM_IN_THE_PAST);
    }
    if (history.latest().filter(last -> !validFrom.isAfter(last.validFrom())).isPresent()) {
      return new Verdict(Reason.VALID_FROM_NOT_AFTER_LATEST);
    }
    return new Verdict(Reason.ALLOWED);
  }
}
