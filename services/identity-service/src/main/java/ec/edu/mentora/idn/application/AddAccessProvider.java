package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.AddAccessProviderResult;
import ec.edu.mentora.idn.application.port.in.AddAccessProviderResult.Status;
import ec.edu.mentora.idn.application.port.in.AddAccessProviderUseCase;
import ec.edu.mentora.idn.application.port.out.AccessProviderStore;
import ec.edu.mentora.idn.application.port.out.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.AccessProvider;
import ec.edu.mentora.idn.domain.AccessProviders;
import ec.edu.mentora.idn.domain.ProviderKind;
import java.util.UUID;

/** Adds a provider that nobody is offered until an administrator enables it. */
public final class AddAccessProvider implements AddAccessProviderUseCase {
  private final AccessProviderStore store;

  private final ProviderAvailabilityPort availability;

  public AddAccessProvider(AccessProviderStore store, ProviderAvailabilityPort availability) {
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
