package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Opens a session for somebody who proves who they are with a user name and a password. */
public interface SignInWithPasswordUseCase {
  SessionResult execute(UUID institutionId, PasswordSignInRequest request);

  /**
   * A sign-in with user name and password: the chosen method, the credentials, where the request
   * comes from and, to replace a temporary password, the new one.
   */
  final class PasswordSignInRequest {
    private final UUID methodId;
    private final PasswordCredentials credentials;
    private final Origin origin;
    private final char @Nullable [] newPassword;

    public PasswordSignInRequest(
        UUID methodId,
        PasswordCredentials credentials,
        Origin origin,
        @Nullable String newPassword) {
      this.methodId = Objects.requireNonNull(methodId, "methodId");
      this.credentials = Objects.requireNonNull(credentials, "credentials");
      this.origin = Objects.requireNonNull(origin, "origin");
      this.newPassword = newPassword == null ? null : newPassword.toCharArray();
    }

    public UUID methodId() {
      return methodId;
    }

    public PasswordCredentials credentials() {
      return credentials;
    }

    public Origin origin() {
      return origin;
    }

    /** A copy of the new password, if one came; whoever asks for it must erase it after use. */
    public char @Nullable [] newPassword() {
      return newPassword == null ? null : Arrays.copyOf(newPassword, newPassword.length);
    }

    /** The application that asks and the address of the request. */
    public record Origin(SessionClient client, String address) {
      public Origin {
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(address, "address");
      }
    }
  }
}
