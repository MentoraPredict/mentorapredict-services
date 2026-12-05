package ec.edu.mentora.idn.application.port.in.account;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A signed-in user who wants another password: who they are, the session that asks, the current
 * password and the new one. It never prints either of them.
 */
public final class PasswordChange implements AutoCloseable {
  private final UUID userId;
  private final @Nullable UUID sessionId;
  private final char[] current;
  private final char[] chosen;

  public PasswordChange(UUID userId, @Nullable UUID sessionId, String current, String chosen) {
    this.userId = Objects.requireNonNull(userId, "userId");
    this.sessionId = sessionId;
    this.current = current.toCharArray();
    this.chosen = chosen.toCharArray();
  }

  public UUID userId() {
    return userId;
  }

  public @Nullable UUID sessionId() {
    return sessionId;
  }

  /** The current password, erased when the request is closed. */
  public char[] current() {
    return Arrays.copyOf(current, current.length);
  }

  /** The new password, erased when the request is closed. */
  public char[] chosen() {
    return Arrays.copyOf(chosen, chosen.length);
  }

  @Override
  public void close() {
    Arrays.fill(current, '\0');
    Arrays.fill(chosen, '\0');
  }

  @Override
  public String toString() {
    return "PasswordChange[userId=" + userId + "]";
  }
}
