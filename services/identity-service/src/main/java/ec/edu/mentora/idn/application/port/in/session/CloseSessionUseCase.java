package ec.edu.mentora.idn.application.port.in.session;

import java.util.UUID;

/** Ends the session of a token, so it cannot be renewed and its access tokens are rejected. */
public interface CloseSessionUseCase {

  /** A token that opens no session is not an error: the session is closed either way. */
  void execute(UUID institutionId, String refreshToken);
}
