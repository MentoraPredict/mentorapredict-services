package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.session.BeginRedirectSignInUseCase;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInStart;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInRequest;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/** Remembers what the application asked for and sends the person to the provider. */
@UseCase
public final class BeginRedirectSignIn implements BeginRedirectSignInUseCase {
  private final SignInMethods methods;
  private final OneTimeSignIns signIns;
  private final RedirectSignInSettings settings;

  public BeginRedirectSignIn(
      SignInMethods methods, OneTimeSignIns signIns, RedirectSignInSettings settings) {
    this.methods = methods;
    this.signIns = signIns;
    this.settings = settings;
  }

  @Override
  public Optional<URI> execute(UUID institutionId, RedirectSignInStart start) {
    URI callback = settings.requiredCallback();
    if (!settings.mayReturnTo(start.returnTo())) {
      return Optional.empty();
    }
    return methods
        .redirection(institutionId, start.methodId())
        .map(
            method -> {
              var state = signIns.random();
              URI page =
                  method
                      .adapter()
                      .start(method.provider(), new SignInRequest(callback, state.value()))
                      .location();
              signIns.await(institutionId, state.hash(), start::pendingUntil);
              return page;
            });
  }
}
