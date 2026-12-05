package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.domain.access.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderSetting;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersRequest;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAccessProviderRequest;
import java.util.List;

/** Converts what the provider routes receive into the application types. */
final class AccessProviderRequestMapper {

  private AccessProviderRequestMapper() {}

  static AccessProviderChange change(AccessProvidersRequest request) {
    List<ProviderSetting> settings =
        request.getProviders().stream()
            .map(
                setting ->
                    new ProviderSetting(setting.getId(), Boolean.TRUE.equals(setting.getEnabled())))
            .toList();
    return new AccessProviderChange(settings, Boolean.TRUE.equals(request.getKeepLocalAccounts()));
  }

  static ProviderKind kind(CreateAccessProviderRequest request) {
    return ProviderKind.valueOf(request.getKind().name());
  }
}
