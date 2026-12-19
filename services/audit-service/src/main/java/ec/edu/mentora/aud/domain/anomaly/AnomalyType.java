package ec.edu.mentora.aud.domain.anomaly;

/** What an alert is about. */
public enum AnomalyType {
  /** An actor accessed far more records than usual. */
  UNUSUAL_ACCESS_VOLUME,
  /** A producer's sequence skips numbers. */
  SEQUENCE_GAP,
  /** A producer stopped publishing while the rest of the platform kept going. */
  SILENT_PRODUCER,
  /** The periodic verification of the chain failed. */
  INTEGRITY_FAILURE,
  /** Someone of the platform read personal data of the institution to give support. */
  SUPPORT_ACCESS
}
