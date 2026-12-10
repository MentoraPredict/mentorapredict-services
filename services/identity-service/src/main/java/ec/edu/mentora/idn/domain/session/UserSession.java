package ec.edu.mentora.idn.domain.session;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A session of a user in one application, renewable until it is idle too long, ends or expires. */
public record UserSession(
    UUID id,
    UUID userId,
    SessionClient client,
    SessionSource source,
    Instant startedAt,
    Instant idleUntil,
    @Nullable Instant endedAt) {

  public UserSession {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(idleUntil, "idleUntil");
  }

  /** A new session of somebody who typed their local password. */
  public static UserSession open(UUID id, UUID userId, SessionClient client, Instant moment) {
    return new UserSession(
        id, userId, client, SessionSource.OWN_PASSWORD, moment, moment.plus(client.idle()), null);
  }

  /** The same session, opened with that access method. */
  public UserSession openedWith(SessionSource method) {
    return new UserSession(id, userId, client, method, startedAt, idleUntil, endedAt);
  }

  public boolean renewableAt(Instant moment) {
    return endedAt == null && moment.isBefore(idleUntil);
  }

  /** The session after being used: idle time counts again, never past the end of its lifetime. */
  public UserSession renewedAt(Instant moment) {
    Instant expiry = startedAt.plus(client.lifetime());
    Instant idle = moment.plus(client.idle());
    return new UserSession(
        id, userId, client, source, startedAt, idle.isBefore(expiry) ? idle : expiry, endedAt);
  }

  /** The session a renewal token belongs to, and whether that token had been used already. */
  public record PresentedToken(UserSession session, boolean used) {
    public PresentedToken {
      Objects.requireNonNull(session, "session");
    }
  }

  /** A session that was ended, and when. */
  public record EndedSession(UUID sessionId, Instant endedAt) {
    public EndedSession {
      Objects.requireNonNull(sessionId, "sessionId");
      Objects.requireNonNull(endedAt, "endedAt");
    }
  }
}
