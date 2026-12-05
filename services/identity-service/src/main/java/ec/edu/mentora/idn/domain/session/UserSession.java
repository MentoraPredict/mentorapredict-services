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
    Instant startedAt,
    Instant idleUntil,
    @Nullable Instant endedAt) {

  public UserSession {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(idleUntil, "idleUntil");
  }

  public static UserSession open(UUID id, UUID userId, SessionClient client, Instant moment) {
    return new UserSession(id, userId, client, moment, moment.plus(client.idle()), null);
  }

  public boolean renewableAt(Instant moment) {
    return endedAt == null && moment.isBefore(idleUntil);
  }

  /** The session after being used: idle time counts again, never past the end of its lifetime. */
  public UserSession renewedAt(Instant moment) {
    Instant expiry = startedAt.plus(client.lifetime());
    Instant idle = moment.plus(client.idle());
    return new UserSession(
        id, userId, client, startedAt, idle.isBefore(expiry) ? idle : expiry, endedAt);
  }
}
