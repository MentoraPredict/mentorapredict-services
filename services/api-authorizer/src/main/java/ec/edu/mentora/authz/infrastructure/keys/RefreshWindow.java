package ec.edu.mentora.authz.infrastructure.keys;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** How long a key set is kept, and how often it may be downloaded again. */
final class RefreshWindow {
  private static final Duration KEPT = Duration.ofMinutes(10);
  private static final Duration PAUSE = Duration.ofSeconds(30);

  private final Clock clock;
  private @Nullable Instant downloaded;
  private @Nullable Instant attempted;

  RefreshWindow(Clock clock) {
    this.clock = clock;
  }

  boolean isFresh() {
    return downloaded != null && clock.instant().isBefore(downloaded.plus(KEPT));
  }

  /** Tells whether a download may start now, and counts it if so. */
  boolean tryDownload() {
    Instant now = clock.instant();
    if (attempted != null && now.isBefore(attempted.plus(PAUSE))) {
      return false;
    }
    attempted = now;
    return true;
  }

  void succeeded() {
    downloaded = attempted;
  }
}
