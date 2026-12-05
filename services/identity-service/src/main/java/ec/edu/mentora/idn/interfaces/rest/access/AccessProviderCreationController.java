package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.AccessProviderCreationApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderStatus;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAccessProviderRequest;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter that adds a provider to the institution of the administrator. */
@RestController
public class AccessProviderCreationController implements AccessProviderCreationApi {
  private final AddAccessProviderUseCase add;

  public AccessProviderCreationController(AddAccessProviderUseCase add) {
    this.add = add;
  }

  @Override
  public ResponseEntity<AccessProviderStatus> addAccessProvider(
      CreateAccessProviderRequest request) {
    AddAccessProviderResult result =
        add.execute(
            TenantContext.require(), AccessProviderRequestMapper.kind(request), request.getName());
    return switch (result.status()) {
      case ADDED ->
          ResponseEntity.status(201)
              .body(AccessProviderMapper.status(Objects.requireNonNull(result.provider())));
      case INVALID -> throw AccessProviderErrors.badRequest();
      case NAME_TAKEN ->
          throw AccessProviderErrors.conflict("The institution has a provider with that name");
      case LOCAL_ACCOUNTS_PRESENT ->
          throw AccessProviderErrors.conflict("The institution already has local accounts");
      case LIMIT_REACHED ->
          throw AccessProviderErrors.conflict("The institution cannot keep more providers");
      case UNAVAILABLE -> throw AccessProviderErrors.unavailable();
    };
  }
}
