package ec.edu.mentora.idn.interfaces;

import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.AccessMethodsApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccessMethodsRequest;
import ec.edu.mentora.idn.interfaces.rest.model.AccessMethodsResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the access methods of the institution of the administrator. */
@RestController
public class AccessMethodController implements AccessMethodsApi {
  private final ReadAccessMethodsUseCase read;
  private final ConfigureAccessMethodsUseCase configure;

  public AccessMethodController(
      ReadAccessMethodsUseCase read, ConfigureAccessMethodsUseCase configure) {
    this.read = read;
    this.configure = configure;
  }

  @Override
  public ResponseEntity<AccessMethodsResponse> getAccessMethods() {
    return ResponseEntity.ok(current(TenantContext.require()));
  }

  @Override
  public ResponseEntity<AccessMethodsResponse> configureAccessMethods(
      AccessMethodsRequest request) {
    UUID institutionId = TenantContext.require();
    return switch (configure
        .execute(institutionId, AccessMethodMapper.settings(request))
        .status()) {
      case SAVED -> ResponseEntity.ok(current(institutionId));
      case INVALID -> throw AccessMethodErrors.badRequest();
      case LAST_ACTIVE_METHOD ->
          throw AccessMethodErrors.conflict("At least one access method must stay active");
      case METHOD_UNAVAILABLE ->
          throw AccessMethodErrors.conflict("A method that is not available cannot be activated");
      case UNAVAILABLE -> throw AccessMethodErrors.unavailable();
    };
  }

  private AccessMethodsResponse current(UUID institutionId) {
    try {
      return AccessMethodMapper.response(read.execute(institutionId));
    } catch (IllegalStateException unavailable) {
      throw AccessMethodErrors.unavailable();
    }
  }
}
