package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.RedirectSignInStart;
import ec.edu.mentora.idn.domain.session.CodeChallenge;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.model.ApplicationKind;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Reads the request that starts a sign-in with a provider. */
final class RedirectStarts {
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
