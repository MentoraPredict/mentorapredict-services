package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.CloseSessionUseCase;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.api.SessionClosureApi;
import ec.edu.mentora.idn.interfaces.rest.model.RefreshTokenRequest;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter that closes sessions. Public: an expired access token must not stop it. */
@RestController
public class SessionClosureController implements SessionClosureApi {
  private final CloseSessionUseCase closure;
  private final InstallationScope installation;
  private final RefreshCookie cookie;

  SessionClosureController(
      CloseSessionUseCase closure, InstallationScope installation, RefreshCookie cookie) {
    this.closure = closure;
    this.installation = installation;
    this.cookie = cookie;
  }

  @Override
  public ResponseEntity<Void> closeSession(
      @Nullable String xMentoraCsrf,
      @Nullable String mentoraRefresh,
      @Nullable RefreshTokenRequest refreshTokenRequest) {
    Optional<PresentedRefreshToken> presented =
        PresentedRefreshToken.read(xMentoraCsrf, mentoraRefresh, refreshTokenRequest);
    presented.ifPresent(this::close);
    return presented.map(PresentedRefreshToken::client).orElse(null) == SessionClient.WEB
        ? ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.remove()).build()
        : ResponseEntity.noContent().build();
  }

  private void close(PresentedRefreshToken presented) {
    var status =
        installation.run(institutionId -> closure.execute(institutionId, presented.token()));
    if (status == CloseSessionUseCase.Status.UNAVAILABLE) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
  }
}
