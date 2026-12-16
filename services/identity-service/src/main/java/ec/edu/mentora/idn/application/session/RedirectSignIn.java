package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInUseCase;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInUseCase.RedirectAnswer;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInUseCase.RedirectSignInStart;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectReturn;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectStartRequest;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Remembers what the application asked for, sends the person to the provider and, when they come
 * back, asks the provider who they are and returns them to the application. The provider is asked
 * outside any transaction, so a slow one holds no connection to the database.
 */
@UseCase
public final class RedirectSignIn implements RedirectSignInUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(RedirectSignIn.class);
  private final SignInMethods methods;
  private final OneTimeSignIns signIns;
  private final RedirectSignInSettings settings;
  private final RedirectAdmission admission;

  public RedirectSignIn(
      SignInMethods methods,
      OneTimeSignIns signIns,
      RedirectSignInSettings settings,
      RedirectAdmission admission) {
    this.methods = methods;
    this.signIns = signIns;
    this.settings = settings;
    this.admission = admission;
  }

  @Override
  public Optional<URI> begin(UUID institutionId, RedirectSignInStart start) {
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
                      .start(method.provider(), new RedirectStartRequest(callback, state.value()))
                      .location();
              signIns.await(institutionId, state.hash(), start::pendingUntil);
              return page;
            });
  }

  @Override
  public Optional<URI> complete(UUID institutionId, RedirectAnswer answer) {
    Optional<PendingSignIn> waiting = signIns.resume(institutionId, answer.state());
    if (waiting.isEmpty()) {
      LOG.info(
          "Sign-in refused: method=PROVIDER reason=UNKNOWN_OR_EXPIRED_STATE institutionId={}",
          institutionId);
    }
    return waiting.map(pending -> back(pending, code(institutionId, pending, answer)));
  }

  /** Empty when the method is no longer offered or the person may not get in. */
  private Optional<String> code(UUID institutionId, PendingSignIn pending, RedirectAnswer answer) {
    return methods
        .redirection(institutionId, pending.methodId())
        .flatMap(
            method -> {
              var outcome =
                  method
                      .adapter()
                      .complete(
                          method.provider(),
                          new RedirectReturn(answer.state(), answer.parameters()));
              return admission.admit(method.provider(), outcome, pending, answer.address());
            });
  }

  private static URI back(PendingSignIn pending, Optional<String> code) {
    String address = pending.returnTo().toString();
    String separator = address.contains("?") ? "&" : "?";
    // The codes are base64url, so they need no escaping.
    String result = code.map(value -> "code=" + value).orElse("error=access_denied");
    return URI.create(address + separator + result);
  }
}
