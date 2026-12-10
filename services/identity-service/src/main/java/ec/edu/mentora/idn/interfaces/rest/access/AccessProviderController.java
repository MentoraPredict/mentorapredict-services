package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AddResult;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessMode;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.AccessProviders.ProviderSetting;
import ec.edu.mentora.idn.interfaces.rest.api.AccessProviderCreationApi;
import ec.edu.mentora.idn.interfaces.rest.api.AccessProvidersApi;
import ec.edu.mentora.idn.interfaces.rest.api.LoginMethodsApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderKind;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderStatus;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersRequest;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProvidersResponse;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAccessProviderRequest;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethod;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethodsResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter of the access providers: the order and the offered providers and the new providers
 * of the institution of the administrator, and the login screen. The login screen is public: it
 * asks before anybody is identified, so the institution is the one of this installation and
 * row-level security limits the read to it.
 */
@RestController
public class AccessProviderController
    implements AccessProvidersApi, AccessProviderCreationApi, LoginMethodsApi {

  private final AccessProviderUseCase providers;
  private final ReadInstallationUseCase installation;

  public AccessProviderController(
      AccessProviderUseCase providers, ReadInstallationUseCase installation) {
    this.providers = providers;
    this.installation = installation;
  }

  @Override
  public ResponseEntity<AccessProvidersResponse> getAccessProviders() {
    return ResponseEntity.ok(current(TenantContext.require()));
  }

  @Override
  public ResponseEntity<AccessProvidersResponse> configureAccessProviders(
      AccessProvidersRequest request) {
    UUID institutionId = TenantContext.require();
    return switch (providers.configure(institutionId, change(request)).status()) {
      case SAVED -> ResponseEntity.ok(current(institutionId));
      case INVALID -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      case LAST_ACTIVE_PROVIDER -> throw conflict("At least one access provider must stay active");
      case PROVIDER_UNAVAILABLE ->
          throw conflict("A provider that is not available cannot be activated");
    };
  }

  @Override
  public ResponseEntity<AccessProviderStatus> addAccessProvider(
      CreateAccessProviderRequest request) {
    AddResult result =
        providers.add(
            TenantContext.require(),
            ProviderKind.valueOf(request.getKind().name()),
            request.getName());
    return switch (result.status()) {
      case ADDED ->
          ResponseEntity.status(HttpStatus.CREATED)
              .body(status(Objects.requireNonNull(result.provider())));
      case INVALID -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      case NAME_TAKEN -> throw conflict("The institution has a provider with that name");
      case LOCAL_ACCOUNTS_PRESENT -> throw conflict("The institution already has local accounts");
      case LIMIT_REACHED -> throw conflict("The institution cannot keep more providers");
    };
  }

  @Override
  public ResponseEntity<LoginMethodsResponse> getLoginMethods() {
    try {
      UUID institutionId = installation.institutionId();
      TenantContext.set(institutionId);
      return ResponseEntity.ok(loginMethods(providers.loginMethods(institutionId)));
    } finally {
      TenantContext.clear();
    }
  }

  private AccessProvidersResponse current(UUID institutionId) {
    List<AccessProviderView> views = providers.read(institutionId);
    AccessMode mode = AccessMode.of(views.stream().map(AccessProviderView::provider).toList());
    return new AccessProvidersResponse(
        ec.edu.mentora.idn.interfaces.rest.model.AccessMode.valueOf(mode.name()),
        views.stream().map(AccessProviderController::status).toList());
  }

  private static AccessProviderChange change(AccessProvidersRequest request) {
    List<ProviderSetting> settings =
        request.getProviders().stream()
            .map(
                setting ->
                    new ProviderSetting(setting.getId(), Boolean.TRUE.equals(setting.getEnabled())))
            .toList();
    return new AccessProviderChange(settings, Boolean.TRUE.equals(request.getKeepLocalAccounts()));
  }

  private static AccessProviderStatus status(AccessProviderView view) {
    AccessProvider provider = view.provider();
    return new AccessProviderStatus(
        provider.id(), api(provider.kind()), provider.name(), provider.enabled(), view.available());
  }

  /** The login screen only needs the identifier, the kind and the name of each provider. */
  private static LoginMethodsResponse loginMethods(List<AccessProvider> offered) {
    return new LoginMethodsResponse(
        offered.stream()
            .map(
                provider ->
                    new LoginMethod(provider.id(), api(provider.kind()), provider.name()))
            .toList());
  }

  private static AccessProviderKind api(ProviderKind kind) {
    return AccessProviderKind.valueOf(kind.name());
  }

  private static ResponseStatusException conflict(String reason) {
    return new ResponseStatusException(HttpStatus.CONFLICT, reason);
  }
}
