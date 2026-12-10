package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.BeginRedirectSignInUseCase;
import ec.edu.mentora.idn.application.port.in.session.CompleteRedirectSignInUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.RedirectSignInApi;
import ec.edu.mentora.idn.interfaces.rest.model.ApplicationKind;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInStart;
import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;
import ec.edu.mentora.idn.domain.session.SessionClient;

/** REST adapter of the way to a provider and back. Public: a browser walks it without a token. */
@RestController
public class RedirectSignInController implements RedirectSignInApi {
  private final BeginRedirectSignInUseCase begin;
  private final CompleteRedirectSignInUseCase complete;
  private final RedirectRequests requests;

  RedirectSignInController(
      BeginRedirectSignInUseCase begin,
      CompleteRedirectSignInUseCase complete,
      RedirectRequests requests) {
    this.begin = begin;
    this.complete = complete;
    this.requests = requests;
  }

  @Override
  public ResponseEntity<Void> beginRedirectSignIn(
      UUID methodId, ApplicationKind client, String returnUri, String codeChallenge) {
    var start = RedirectStarts.read(methodId, client, returnUri, codeChallenge);
    return redirect(requests.run(institutionId -> begin.execute(institutionId, start)));
  }

  @Override
  public ResponseEntity<Void> completeRedirectSignIn(
      String state, @Nullable String code, @Nullable String error) {
    var answer = requests.answer(state, code);
    return redirect(requests.run(institutionId -> complete.execute(institutionId, answer)));
  }

  /** The address carries one-time values, so it is neither cached nor passed on. */
  private static ResponseEntity<Void> redirect(Optional<URI> location) {
    return location
        .map(
            address ->
                ResponseEntity.status(HttpStatus.FOUND)
                    .location(address)
                    .cacheControl(CacheControl.noStore())
                    .header("Referrer-Policy", "no-referrer")
                    .<Void>build())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST));
  }

  /** Reads the request that starts a sign-in with a provider. */
  private static final class RedirectStarts {
    private RedirectStarts() {}

    static RedirectSignInStart read(
        UUID methodId, ApplicationKind client, String returnUri, String codeChallenge) {
      try {
        return new RedirectSignInStart(
            methodId,
            SessionClient.valueOf(client.name()),
            URI.create(returnUri),
            new CodeChallenge(codeChallenge));
      } catch (IllegalArgumentException malformed) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid request", malformed);
      }
    }
  }
}
