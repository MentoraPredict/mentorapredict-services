package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.domain.access.AccessMode;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderKind;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderStatus;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersResponse;
import java.util.List;

/** Converts between the generated REST models of the providers and the application types. */
final class AccessProviderMapper {
  private AccessProviderMapper() {}

  static AccessProvidersResponse response(List<AccessProviderView> providers) {
    AccessMode mode = AccessMode.of(providers.stream().map(AccessProviderView::provider).toList());
    return new AccessProvidersResponse(
        ec.edu.mentora.idn.interfaces.rest.model.AccessMode.valueOf(mode.name()),
        providers.stream().map(AccessProviderMapper::status).toList());
  }

  static AccessProviderKind api(ProviderKind kind) {
    return AccessProviderKind.valueOf(kind.name());
  }

  static AccessProviderStatus status(AccessProviderView view) {
    AccessProvider provider = view.provider();
    return new AccessProviderStatus(
        provider.id(), api(provider.kind()), provider.name(), provider.enabled(), view.available());
  }
}
