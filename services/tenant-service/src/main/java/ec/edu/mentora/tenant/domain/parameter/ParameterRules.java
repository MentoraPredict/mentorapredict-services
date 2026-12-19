package ec.edu.mentora.tenant.domain.parameter;

import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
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
    VALID_FROM_NOT_AFTER_LATEST,
    /** A change of grading periods has to start after today: it rules a coming school year. */
    VALID_FROM_NOT_AFTER_TODAY,
    /** The funding of the institution is not registered, so its grading periods are not known. */
    FUNDING_NOT_REGISTERED,
    /** An ordinary public school works by terms: three periods. */
    PERIODS_MUST_BE_THREE,
    /** The number of grading periods is outside what the institution may choose. */
    PERIODS_OUT_OF_RANGE,
    /** No version starts on the day that was asked to archive. */
    VERSION_NOT_FOUND,
    /** The version already started, so it can no longer be archived. */
    VERSION_NOT_SCHEDULED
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
   * Decides whether a version can be added to the history of its parameter.
   *
   * @param history the versions of the parameter as they are now
   * @param version what to add
   * @param classification how the institution is classified now
   * @param today today in the time zone of the institution
   */
  public static Verdict check(
      ParameterHistory history,
      ParameterVersion version,
      Classification classification,
      LocalDate today) {
    LocalDate validFrom = version.validFrom();
    if (validFrom.isBefore(today)) {
      return new Verdict(Reason.VALID_FROM_IN_THE_PAST);
    }
    if (version.code().startsAfterToday() && validFrom.equals(today)) {
      return new Verdict(Reason.VALID_FROM_NOT_AFTER_TODAY);
    }
    if (history.latest().filter(last -> !validFrom.isAfter(last.validFrom())).isPresent()) {
      return new Verdict(Reason.VALID_FROM_NOT_AFTER_LATEST);
    }
    return new Verdict(valueReason(version.value(), classification));
  }

  /**
   * Decides whether the version that starts on {@code validFrom} can be archived: it has to exist
   * and not have started yet.
   *
   * @param history the versions of the parameter as they are now, without the archived ones
   * @param validFrom the first day of the version to archive
   * @param today today in the time zone of the institution
   */
  public static Verdict checkArchive(
      ParameterHistory history, LocalDate validFrom, LocalDate today) {
    boolean exists =
        history.all().stream().anyMatch(dated -> dated.version().validFrom().equals(validFrom));
    if (!exists) {
      return new Verdict(Reason.VERSION_NOT_FOUND);
    }
    if (!validFrom.isAfter(today)) {
      return new Verdict(Reason.VERSION_NOT_SCHEDULED);
    }
    return new Verdict(Reason.ALLOWED);
  }

  private static Reason valueReason(ParameterValue value, Classification classification) {
    return switch (value) {
      case GradingPeriods periods -> GradingPeriodsRules.check(periods, classification);
    };
  }
}
