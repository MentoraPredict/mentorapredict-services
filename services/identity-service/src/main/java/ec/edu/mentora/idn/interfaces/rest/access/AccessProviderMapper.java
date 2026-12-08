package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderSetting;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderKind;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderStatus;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersRequest;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersResponse;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAccessProviderRequest;
import java.util.List;

/** Converts between the generated REST models of the providers and the application types. */
final class AccessProviderMapper {
  private AccessProviderMapper() {}

  static List<ProviderSetting> settings(AccessProvidersRequest request) {
    return request.getProviders().stream()
        .map(
            setting ->
                new ProviderSetting(setting.getId(), Boolean.TRUE.equals(setting.getEnabled())))
        .toList();
  }

  static ProviderKind kind(CreateAccessProviderRequest request) {
    return ProviderKind.valueOf(request.getKind().name());
  }

  static AccessProvidersResponse response(List<AccessProviderView> providers) {
    return new AccessProvidersResponse(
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
