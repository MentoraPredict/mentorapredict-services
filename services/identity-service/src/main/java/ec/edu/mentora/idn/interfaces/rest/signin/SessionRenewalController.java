package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.RenewSessionUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.SessionRenewalApi;
import ec.edu.mentora.idn.interfaces.rest.model.RefreshTokenRequest;
import ec.edu.mentora.idn.interfaces.rest.model.SessionResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter of the renewal. Public: the renewal token is the credential. */
@RestController
public class SessionRenewalController implements SessionRenewalApi {
  private final RenewSessionUseCase renewal;
  private final InstallationScope installation;
  private final SessionAnswers answers;

  SessionRenewalController(
      RenewSessionUseCase renewal, InstallationScope installation, SessionAnswers answers) {
    this.renewal = renewal;
    this.installation = installation;
    this.answers = answers;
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
                renewal.execute(institutionId, presented.token(), presented.client())));
  }
}
