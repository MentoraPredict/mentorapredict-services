package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.api.SignInApi;
import ec.edu.mentora.idn.interfaces.rest.model.SessionResponse;
import ec.edu.mentora.idn.interfaces.rest.model.SignInRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInRequest;
import ec.edu.mentora.idn.interfaces.rest.signin.SessionRefreshController.PresentedRefreshToken;

/** REST adapter of the sign-in with user name and password. Public: it is how to get a token. */
@RestController
public class SignInController implements SignInApi {
  private final SignInWithPasswordUseCase signIn;
  private final SignInRequests requests;
  private final SessionAnswers answers;

  SignInController(
      SignInWithPasswordUseCase signIn, SignInRequests requests, SessionAnswers answers) {
    this.signIn = signIn;
    this.requests = requests;
    this.answers = answers;
  }

  @Override
  public ResponseEntity<SessionResponse> createSession(
      SignInRequest signInRequest, @Nullable String xMentoraCsrf) {
    SessionClient client = SessionClient.valueOf(signInRequest.getClient().name());
    // The answer to the web stores a cookie, so another site must not be able to ask for it.
    if (client == SessionClient.WEB) {
      PresentedRefreshToken.requireCsrfHeader(xMentoraCsrf);
    }
    return answers.of(requests.run(signInRequest, client, signIn));
  }
}
