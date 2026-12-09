package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort;
import ec.edu.mentora.idn.domain.access.ProviderRef;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/** The offered methods that sign in on the page of the provider. */
@UseCase
public final class RedirectSignInMethods {
  private final ListLoginMethodsUseCase offered;
  private final AccessProviderRegistry registry;

  public RedirectSignInMethods(ListLoginMethodsUseCase offered, AccessProviderRegistry registry) {
    this.offered = offered;
    this.registry = registry;
  }

  /** The method with that identifier and the adapter that signs in with it, when offered. */
  public Optional<Redirection> find(UUID institutionId, UUID methodId) {
    return offered.execute(institutionId).stream()
        .filter(method -> method.id().equals(methodId))
        .findFirst()
        .flatMap(
            method ->
                registry
                    .find(method.kind(), RedirectSignInPort.class)
                    .map(
                        adapter ->
                            new Redirection(
                                new ProviderRef(institutionId, method.id(), method.kind()),
                                adapter)));
  }

  /** One method and how to sign in with it. */
  public record Redirection(ProviderRef provider, RedirectSignInPort adapter) {}
}
