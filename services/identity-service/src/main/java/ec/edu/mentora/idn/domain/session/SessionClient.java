package ec.edu.mentora.idn.domain.session;

import java.time.Duration;

/**
 * The applications of the platform that open sessions, and how long theirs last: without use and
 * altogether (DOC-ARQ-07, section 5.3).
 */
public enum SessionClient {
  WEB("mentora-web", Duration.ofMinutes(30), Duration.ofHours(10)),
  MOBILE("mentora-mobile", Duration.ofDays(14), Duration.ofDays(90));

  private final String clientId;
  private final Duration idle;
  private final Duration lifetime;

  SessionClient(String clientId, Duration idle, Duration lifetime) {
    this.clientId = clientId;
    this.idle = idle;
    this.lifetime = lifetime;
  }

  /** Value of {@code azp} in the tokens of its sessions. */
  public String clientId() {
    return clientId;
  }

  public Duration idle() {
    return idle;
  }

  public Duration lifetime() {
    return lifetime;
  }
}
