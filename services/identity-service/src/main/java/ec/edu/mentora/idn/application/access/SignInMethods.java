package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AccessProviderView;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What the sign-in needs to know about the methods an institution offers: whether its local
 * accounts are offered, and which offered methods sign in on the page of the provider.
 */
@UseCase
public final class SignInMethods {

  private final AccessProviderUseCase providers;
  private final AccessProviderRegistry registry;

  public SignInMethods(AccessProviderUseCase providers, AccessProviderRegistry registry) {
    this.providers = providers;
    this.registry = registry;
  }

  /** Whether the method with that identifier is the local accounts and is offered. */
  public boolean localOfferedAs(UUID institutionId, UUID methodId) {
    return anyLocalOffered(institutionId, view -> view.provider().id().equals(methodId));
  }

  /** Whether the institution offers signing in with its local accounts. */
  public boolean localOffered(UUID institutionId) {
    return anyLocalOffered(institutionId, view -> true);
  }

  /** The method with that identifier and the adapter that signs in with it, when offered. */
  public Optional<Redirection> redirection(UUID institutionId, UUID methodId) {
    return providers.loginMethods(institutionId).stream()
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

  private boolean anyLocalOffered(UUID institutionId, Predicate<AccessProviderView> wanted) {
    return providers.read(institutionId).stream()
        .filter(view -> view.provider().kind() == ProviderKind.LOCAL)
        .filter(view -> view.provider().enabled() && view.available())
        .anyMatch(wanted);
  }

  /** One method and how to sign in with it. */
  public record Redirection(ProviderRef provider, RedirectSignInPort adapter) {}
}
