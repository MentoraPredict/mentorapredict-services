package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult.Status;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderUseCase;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Adds a provider that nobody is offered until an administrator enables it. */
@UseCase
public final class AddAccessProvider implements AddAccessProviderUseCase {
  private final AccessProviderStorePort store;

  private final ProviderAvailabilityPort availability;

  public AddAccessProvider(AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public AddAccessProviderResult execute(UUID institutionId, ProviderKind kind, String name) {
    AccessProvider provider;
    try {
      provider = new AccessProvider(UUID.randomUUID(), kind, name, false);
    } catch (IllegalArgumentException invalid) {
      return AddAccessProviderResult.of(Status.INVALID);
    }
    try {
      return store.inTransaction(institutionId, () -> add(institutionId, provider));
    } catch (IllegalStateException unavailable) {
      return AddAccessProviderResult.of(Status.UNAVAILABLE);
    }
  }

  private AddAccessProviderResult add(UUID institutionId, AccessProvider provider) {
    AccessProviders current =
        store.find(institutionId).orElseGet(() -> AccessProviders.initial(institutionId));
    if (provider.kind() == ProviderKind.LOCAL && current.hasLocalAccounts()) {
      return AddAccessProviderResult.of(Status.LOCAL_ACCOUNTS_PRESENT);
    }
    if (current.hasName(provider.name())) {
      return AddAccessProviderResult.of(Status.NAME_TAKEN);
    }
    if (current.providers().size() >= AccessProviders.MAX_PROVIDERS) {
      return AddAccessProviderResult.of(Status.LIMIT_REACHED);
    }
    store.save(institutionId, current.with(provider));
    boolean available = availability.isAvailable(institutionId, provider.kind());
    return AddAccessProviderResult.added(new AccessProviderView(provider, available));
  }
}
