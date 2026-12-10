package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.api.SessionClosureApi;
import ec.edu.mentora.idn.interfaces.rest.api.SessionRenewalApi;
import ec.edu.mentora.idn.interfaces.rest.model.RefreshTokenRequest;
import ec.edu.mentora.idn.interfaces.rest.model.SessionResponse;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter that renews and closes sessions. Public: the renewal token is the credential, and an
 * expired access token must not stop anybody from closing a session.
 */
@RestController
public class SessionRefreshController implements SessionRenewalApi, SessionClosureApi {

  private final SessionUseCase sessions;
  private final InstallationScope installation;
  private final SessionAnswers answers;
  private final RefreshCookie cookie;

  SessionRefreshController(
      SessionUseCase sessions,
      InstallationScope installation,
      SessionAnswers answers,
      RefreshCookie cookie) {
    this.sessions = sessions;
    this.installation = installation;
    this.answers = answers;
    this.cookie = cookie;
  }

  @Override
  public ResponseEntity<SessionResponse> renewSession(
      @Nullable String xMentoraCsrf,
      @Nullable String mentoraRefresh,
      @Nullable RefreshTokenRequest refreshTokenRequest) {
    PresentedRefreshToken presented =
        PresentedRefreshToken.read(xMentoraCsrf, mentoraRefresh, refreshTokenRequest)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    return answers.of(
        installation.run(
            institutionId ->
                sessions.renew(institutionId, presented.token(), presented.client())));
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
    installation.run(
        institutionId -> {
          sessions.close(institutionId, presented.token());
          return Boolean.TRUE;
        });
  }
}
