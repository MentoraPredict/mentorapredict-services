package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.ExchangeSignInCodeUseCase.CodeExchange;
import ec.edu.mentora.idn.application.port.in.session.ExchangeSignInCodeUseCase;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.api.RedirectSessionApi;
import ec.edu.mentora.idn.interfaces.rest.model.RedirectSessionRequest;
import ec.edu.mentora.idn.interfaces.rest.model.SessionResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import ec.edu.mentora.idn.interfaces.rest.signin.SessionRefreshController.PresentedRefreshToken;

/** REST adapter of the exchange of a one-time code for a session. */
@RestController
public class RedirectSessionController implements RedirectSessionApi {
  private final ExchangeSignInCodeUseCase exchange;
  private final InstallationScope installation;
  private final SessionAnswers answers;

  RedirectSessionController(
      ExchangeSignInCodeUseCase exchange, InstallationScope installation, SessionAnswers answers) {
    this.exchange = exchange;
    this.installation = installation;
    this.answers = answers;
  }

  @Override
  public ResponseEntity<SessionResponse> createRedirectSession(
      RedirectSessionRequest redirectSessionRequest, @Nullable String xMentoraCsrf) {
    SessionClient client = SessionClient.valueOf(redirectSessionRequest.getClient().name());
    // The answer to the web stores a cookie, so another site must not be able to ask for it.
    if (client == SessionClient.WEB) {
      PresentedRefreshToken.requireCsrfHeader(xMentoraCsrf);
    }
    var presented =
        new CodeExchange(
            redirectSessionRequest.getCode(), redirectSessionRequest.getCodeVerifier(), client);
    return answers.of(
        installation.run(institutionId -> exchange.execute(institutionId, presented)));
  }
}
