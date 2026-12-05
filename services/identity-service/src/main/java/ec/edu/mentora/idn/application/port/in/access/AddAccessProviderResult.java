package ec.edu.mentora.idn.application.port.in.access;

import org.jspecify.annotations.Nullable;

/** Outcome of adding a provider to an institution. */
public record AddAccessProviderResult(Status status, @Nullable AccessProviderView provider) {

  /** The possible outcomes. */
  public enum Status {
    ADDED,
    INVALID,
    NAME_TAKEN,
    /** The institution already has its provider of local accounts. */
    LOCAL_ACCOUNTS_PRESENT,
    LIMIT_REACHED,
    UNAVAILABLE
  }

  /** The provider was added, not offered yet. */
  public static AddAccessProviderResult added(AccessProviderView provider) {
    return new AddAccessProviderResult(Status.ADDED, provider);
  }

  /** An outcome that carries no provider. */
  public static AddAccessProviderResult of(Status status) {
    return new AddAccessProviderResult(status, null);
  }
}
