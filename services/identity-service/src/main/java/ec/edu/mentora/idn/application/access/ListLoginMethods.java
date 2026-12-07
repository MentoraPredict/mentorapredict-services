package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.UUID;

/** Offers the enabled providers that can be used, and the Keycloak accounts when none can. */
@UseCase
public final class ListLoginMethods implements ListLoginMethodsUseCase {
  private final ReadAccessProvidersUseCase providers;

  public ListLoginMethods(ReadAccessProvidersUseCase providers) {
    this.providers = providers;
  }

  @Override
  public List<AccessProvider> execute(UUID institutionId) {
    List<AccessProviderView> all = providers.execute(institutionId);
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
            .orElseGet(() -> AccessProviders.initial(institutionId).providers().getFirst()));
  }
}
