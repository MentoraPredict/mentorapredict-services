package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What an institution does with its access providers: read them, add one, choose which are offered
 * and in which order, and list what the login screen shows before anybody has signed in.
 */
public interface AccessProviderUseCase {

  /**
   * Reads the providers in the order the login screen offers them. An institution that never saved
   * its providers has only its Keycloak accounts.
   *
   * @throws ServiceUnavailableException when the storage cannot be reached
   */
  List<AccessProviderView> read(UUID institutionId);

  /** Adds the provider at the end of the list, not offered. Setting up its connection is apart. */
  AddResult register(UUID institutionId, ProviderKind kind, String name);

  /**
   * The settings of the change name every provider once; their order is the order of the login
   * screen. Existing accounts are never touched.
   */
  ConfigureResult configure(UUID institutionId, AccessProviderChange change);

  /**
   * Only enabled providers that can be used, in the configured order. When none qualifies, the
   * Keycloak accounts are offered so nobody is left without a way in.
   *
   * @throws ServiceUnavailableException when the storage cannot be reached
   */
  List<AccessProvider> loginMethods(UUID institutionId);

  /** One provider as an administrator sees it. */
  record AccessProviderView(AccessProvider provider, boolean available) {
    public AccessProviderView {
      Objects.requireNonNull(provider, "provider");
    }
  }

  /** Outcome of adding a provider to an institution. */
  record AddResult(AddStatus status, @Nullable AccessProviderView provider) {

    /** The provider was added, not offered yet. */
    public static AddResult added(AccessProviderView provider) {
      return new AddResult(AddStatus.ADDED, provider);
    }

    /** An outcome that carries no provider. */
    public static AddResult of(AddStatus status) {
      return new AddResult(status, null);
    }
  }

  /** The possible outcomes of adding a provider. */
  enum AddStatus {
    ADDED,
    INVALID,
    NAME_TAKEN,
    /** The institution already has its provider of local accounts. */
    LOCAL_ACCOUNTS_PRESENT,
    LIMIT_REACHED
  }

  /** Outcome of saving which providers an institution offers and in which order. */
  record ConfigureResult(ConfigureStatus status) {}

  /** The possible outcomes of saving the offered providers. */
  enum ConfigureStatus {
    SAVED,
    /** The list does not name every provider exactly once. */
    INVALID,
    /** No provider would stay offered. */
    LAST_ACTIVE_PROVIDER,
    /** The change offers a provider that cannot be used yet. */
    PROVIDER_UNAVAILABLE
  }
}
