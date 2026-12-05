package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.AccessProvidersApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersRequest;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the order and the offered providers of the institution of the administrator. */
@RestController
public class AccessProviderController implements AccessProvidersApi {
  private final ReadAccessProvidersUseCase read;
  private final ConfigureAccessProvidersUseCase configure;

  public AccessProviderController(
      ReadAccessProvidersUseCase read, ConfigureAccessProvidersUseCase configure) {
    this.read = read;
    this.configure = configure;
  }

  @Override
  public ResponseEntity<AccessProvidersResponse> getAccessProviders() {
    return ResponseEntity.ok(current(TenantContext.require()));
  }

  @Override
  public ResponseEntity<AccessProvidersResponse> configureAccessProviders(
      AccessProvidersRequest request) {
    UUID institutionId = TenantContext.require();
    return switch (configure
        .execute(institutionId, AccessProviderRequestMapper.change(request))
        .status()) {
      case SAVED -> ResponseEntity.ok(current(institutionId));
      case INVALID -> throw AccessProviderErrors.badRequest();
      case LAST_ACTIVE_PROVIDER ->
          throw AccessProviderErrors.conflict("At least one access provider must stay active");
      case PROVIDER_UNAVAILABLE ->
          throw AccessProviderErrors.conflict(
              "A provider that is not available cannot be activated");
      case UNAVAILABLE -> throw AccessProviderErrors.unavailable();
    };
  }

  private AccessProvidersResponse current(UUID institutionId) {
    try {
      return AccessProviderMapper.response(read.execute(institutionId));
    } catch (IllegalStateException unavailable) {
      throw AccessProviderErrors.unavailable();
    }
  }
}
