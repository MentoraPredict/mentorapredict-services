package ec.edu.mentora.idn.domain.session;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A session that was ended, and when. */
public record EndedSession(UUID sessionId, Instant endedAt) {
  public EndedSession {
    Objects.requireNonNull(sessionId, "sessionId");
    Objects.requireNonNull(endedAt, "endedAt");
  }
}
