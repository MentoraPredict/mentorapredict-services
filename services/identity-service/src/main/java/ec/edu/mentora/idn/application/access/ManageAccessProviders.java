package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads, adds and arranges the providers of an institution. Adding or arranging only writes the
 * settings: no account is created, changed or deleted, and nobody is offered a provider that an
 * administrator did not enable and that cannot be used.
 */
@UseCase
public final class ManageAccessProviders implements AccessProviderUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageAccessProviders.class);
  private final AccessProviderStorePort store;
  private final ProviderAvailabilityPort availability;

  public ManageAccessProviders(
      AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public List<AccessProviderView> read(UUID institutionId) {
    AccessProviders saved =
        store.find(institutionId).orElseGet(() -> AccessProviders.initial(institutionId));
    return saved.providers().stream()
        .map(
            provider ->
                new AccessProviderView(
                    provider, availability.isAvailable(institutionId, provider.kind())))
        .toList();
  }

  @Override
  public AddResult register(UUID institutionId, ProviderKind kind, String name) {
    AccessProvider provider;
    try {
      provider = new AccessProvider(UUID.randomUUID(), kind, name, false);
    } catch (IllegalArgumentException invalid) {
      return AddResult.of(AddStatus.INVALID);
    }
    AddResult result = store.inTransaction(institutionId, () -> append(institutionId, provider));
    if (result.status() == AddStatus.ADDED) {
      // The name is free text, so only the identifier and the kind are written.
      LOG.info("Access method added: providerId={} kind={}", provider.id(), kind);
    }
    return result;
  }

  @Override
  public ConfigureResult configure(UUID institutionId, AccessProviderChange change) {
    ConfigureStatus status =
        store.inTransaction(institutionId, () -> arrange(institutionId, change));
    if (status == ConfigureStatus.SAVED) {
      LOG.info(
          "Access methods changed: enabled={}",
          change.settings().stream()
              .filter(AccessProviders.ProviderSetting::enabled)
              .map(AccessProviders.ProviderSetting::providerId)
              .toList());
    }
    return new ConfigureResult(status);
  }

  @Override
  public List<AccessProvider> loginMethods(UUID institutionId) {
    List<AccessProviderView> all = read(institutionId);
    List<AccessProvider> offered =
        all.stream()
            .filter(view -> view.provider().enabled() && view.available())
            .map(AccessProviderView::provider)
            .toList();
    if (!offered.isEmpty()) {
      return offered;
    }
    return List.of(
        all.stream()
            .map(AccessProviderView::provider)
            .filter(provider -> provider.kind() == ProviderKind.KEYCLOAK)
            .findFirst()
            .orElseGet(() -> AccessProviders.keycloakAccounts(institutionId)));
  }

  private AddResult append(UUID institutionId, AccessProvider provider) {
    AccessProviders current =
        store.find(institutionId).orElseGet(() -> AccessProviders.initial(institutionId));
    if (provider.kind() == ProviderKind.LOCAL && current.hasLocalAccounts()) {
      return AddResult.of(AddStatus.LOCAL_ACCOUNTS_PRESENT);
    }
    if (current.hasName(provider.name())) {
      return AddResult.of(AddStatus.NAME_TAKEN);
    }
    if (current.providers().size() >= AccessProviders.MAX_PROVIDERS) {
      return AddResult.of(AddStatus.LIMIT_REACHED);
    }
    store.save(institutionId, current.with(provider));
    boolean available = availability.isAvailable(institutionId, provider.kind());
    return AddResult.added(new AccessProviderView(provider, available));
  }

  private ConfigureStatus arrange(UUID institutionId, AccessProviderChange change) {
    Optional<AccessProviders> arranged =
        store
            .find(institutionId)
            .orElseGet(() -> AccessProviders.initial(institutionId))
            .apply(change);
    if (arranged.isEmpty()) {
      return ConfigureStatus.INVALID;
    }
    AccessProviders requested = arranged.get();
    if (!requested.hasEnabledProvider()) {
      return ConfigureStatus.LAST_ACTIVE_PROVIDER;
    }
    boolean offersUnavailable =
        requested.providers().stream()
            .anyMatch(
                provider ->
                    provider.enabled()
                        && !availability.isAvailable(institutionId, provider.kind()));
    if (offersUnavailable) {
      return ConfigureStatus.PROVIDER_UNAVAILABLE;
    }
    store.save(institutionId, requested);
    return ConfigureStatus.SAVED;
  }
}
