package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.AccessProviderStore;
import ec.edu.mentora.idn.application.port.out.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.AccessProviders;
import java.util.List;
import java.util.UUID;

/** Shows the saved providers, or the initial one, with what each institution can use. */
public final class ReadAccessProviders implements ReadAccessProvidersUseCase {
  private final AccessProviderStore store;
  private final ProviderAvailabilityPort availability;

  public ReadAccessProviders(AccessProviderStore store, ProviderAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public List<AccessProviderView> execute(UUID institutionId) {
    AccessProviders saved =
        store.find(institutionId).orElseGet(() -> AccessProviders.initial(institutionId));
    return saved.providers().stream()
        .map(
            provider ->
                new AccessProviderView(
                    provider, availability.isAvailable(institutionId, provider.kind())))
        .toList();
  }
}
