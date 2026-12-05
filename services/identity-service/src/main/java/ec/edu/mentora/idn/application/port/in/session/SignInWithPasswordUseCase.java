package ec.edu.mentora.idn.application.port.in.session;

import java.util.UUID;

/** Opens a session for somebody who proves who they are with a user name and a password. */
public interface SignInWithPasswordUseCase {
  SessionResult execute(UUID institutionId, PasswordSignInRequest request);
}
