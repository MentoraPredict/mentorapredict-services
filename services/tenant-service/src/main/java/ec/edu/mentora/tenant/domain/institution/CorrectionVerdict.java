package ec.edu.mentora.tenant.domain.institution;

/** What the store found when it checked a correction of the institution under its locks. */
public enum CorrectionVerdict {
  /** The correction was saved. */
  SAVED,
  /**
   * The correction was saved and it completed the data, so the institution was registered and its
   * event is waiting in the outbox.
   */
  SAVED_AND_REGISTERED,
  /** The funding does not allow a module that is on. */
  FUNDING_CONFLICTS_WITH_MODULE,
  /** The classification makes the grading periods in force or scheduled a rule breaker. */
  CLASSIFICATION_CONFLICTS_WITH_PERIODS
}
