package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase.PasswordSignInRequest;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.model.SignInRequest;
import org.springframework.stereotype.Component;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInRequest;

/** Runs a sign-in for the institution of the installation, with the password erased at the end. */
@Component
class SignInRequests {
  private final InstallationScope installation;
  private final ClientAddress address;

  SignInRequests(InstallationScope installation, ClientAddress address) {
    this.installation = installation;
    this.address = address;
  }

  SessionResult run(SignInRequest request, SessionClient client, SignInWithPasswordUseCase signIn) {
    try (PasswordCredentials credentials =
        new PasswordCredentials(request.getUsername(), request.getPassword().toCharArray())) {
      PasswordSignInRequest attempt =
          new PasswordSignInRequest(
              request.getMethodId(),
              credentials,
              new PasswordSignInRequest.Origin(client, address.current()),
              request.getNewPassword());
      return installation.run(institutionId -> signIn.execute(institutionId, attempt));
    }
  }
}
