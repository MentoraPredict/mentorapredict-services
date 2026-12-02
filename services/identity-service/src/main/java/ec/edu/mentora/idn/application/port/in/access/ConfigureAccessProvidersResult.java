package ec.edu.mentora.idn.application.port.in.access;

/** Outcome of saving which providers an institution offers and in which order. */
public record ConfigureAccessProvidersResult(Status status) {

  /** The possible outcomes. */
  public enum Status {
    SAVED,
    /** The list does not name every provider exactly once. */
    INVALID,
    /** No provider would stay offered. */
    LAST_ACTIVE_PROVIDER,
    /** The change offers a provider that cannot be used yet. */
    PROVIDER_UNAVAILABLE,
    UNAVAILABLE
  }
}
