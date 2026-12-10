package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.session.CompleteRedirectSignInUseCase;
import ec.edu.mentora.idn.application.port.in.session.RedirectAnswer;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectReturn;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/**
 * Asks the provider who came back and returns the person to the application. The provider is asked
 * outside any transaction, so a slow one holds no connection to the database.
 */
@UseCase
public final class CompleteRedirectSignIn implements CompleteRedirectSignInUseCase {
  private final SignInMethods methods;
  private final OneTimeSignIns signIns;
  private final RedirectAdmission admission;

  public CompleteRedirectSignIn(
      SignInMethods methods, OneTimeSignIns signIns, RedirectAdmission admission) {
    this.methods = methods;
    this.signIns = signIns;
    this.admission = admission;
  }

  @Override
  public Optional<URI> execute(UUID institutionId, RedirectAnswer answer) {
    return signIns
        .resume(institutionId, answer.state())
        .map(pending -> back(pending, code(institutionId, pending, answer)));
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
