package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;
import java.time.Instant;
import java.util.Objects;

/** What the owner of a session does with it: exchanging its token for new ones, or ending it. */
public interface SessionUseCase {

  /**
   * Exchanges the token of a session for new ones. Each token serves once: presenting a used one
   * ends the session. A token only serves the kind of application it was given to.
   */
  SessionResult renew(UUID institutionId, String refreshToken, SessionClient client);

  /**
   * Ends the session of a token, so it cannot be renewed and its access tokens are rejected. A
   * token that opens no session is not an error: the session is closed either way.
   */
  void close(UUID institutionId, String refreshToken);

  /** Outcome of opening or renewing a session. Only a success carries one. */
  record SessionResult(Status status, @Nullable IssuedSession session) {

    public static SessionResult of(Status status) {
      return new SessionResult(status, null);
    }

    public static SessionResult rejected() {
      return of(Status.REJECTED);
    }

    public static SessionResult passwordChangeRequired() {
      return of(Status.PASSWORD_CHANGE_REQUIRED);
    }

    public static SessionResult passwordNotAcceptable() {
      return of(Status.PASSWORD_NOT_ACCEPTABLE);
    }

    public static SessionResult opened(IssuedSession session) {
      return new SessionResult(Status.OPENED, session);
    }

    /** What happened. */
    public enum Status {
      OPENED,
      /** No reason is given: it would tell whether an account exists or is locked. */
      REJECTED,
      /** The password was right but temporary: it has to come with a new one. */
      PASSWORD_CHANGE_REQUIRED,
      /** The new password does not meet the rules or is a compromised one. */
      PASSWORD_NOT_ACCEPTABLE,
      /** Too many refused attempts came from the same address. */
      TOO_MANY_ATTEMPTS
    }
  }

  /**
   * What an application receives to use a session: an access token and the token that renews it,
   * which stops working at the given moment unless it is used before.
   */
  record IssuedSession(
      IssuedAccessToken accessToken,
      String refreshToken,
      Instant refreshExpiresAt,
      SessionClient client) {

    public IssuedSession {
      Objects.requireNonNull(accessToken, "accessToken");
      Objects.requireNonNull(refreshToken, "refreshToken");
      Objects.requireNonNull(refreshExpiresAt, "refreshExpiresAt");
      Objects.requireNonNull(client, "client");
    }

    /** The tokens are credentials, so they are never printed. */
    @Override
    public String toString() {
      return "IssuedSession[client=" + client + ", refreshExpiresAt=" + refreshExpiresAt + "]";
    }
  }
}
