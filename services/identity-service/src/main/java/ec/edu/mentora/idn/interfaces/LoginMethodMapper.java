package ec.edu.mentora.idn.interfaces;

import ec.edu.mentora.idn.domain.AccessProvider;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethod;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethodsResponse;
import java.util.List;

/** Shows the login screen only what it needs of each provider. */
final class LoginMethodMapper {
  private LoginMethodMapper() {}

  static LoginMethodsResponse response(List<AccessProvider> providers) {
    return new LoginMethodsResponse(
        providers.stream()
            .map(
                provider ->
                    new LoginMethod(
                        provider.id(), AccessProviderMapper.api(provider.kind()), provider.name()))
            .toList());
  }
}
