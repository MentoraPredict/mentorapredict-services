package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;
import java.util.function.Predicate;

/** Tells whether an institution offers signing in with its local accounts. */
@UseCase
public final class LocalSignInMethod {
  private final ReadAccessProvidersUseCase providers;

  public LocalSignInMethod(ReadAccessProvidersUseCase providers) {
    this.providers = providers;
  }

  /** Whether the method with that identifier is the local accounts and is offered. */
  public boolean offeredAs(UUID institutionId, UUID methodId) {
    return anyOffered(institutionId, view -> view.provider().id().equals(methodId));
  }

  public boolean offered(UUID institutionId) {
    return anyOffered(institutionId, view -> true);
  }

  private boolean anyOffered(UUID institutionId, Predicate<AccessProviderView> wanted) {
    return providers.execute(institutionId).stream()
        .filter(view -> view.provider().kind() == ProviderKind.LOCAL)
        .filter(view -> view.provider().enabled() && view.available())
        .anyMatch(wanted);
  }
}
