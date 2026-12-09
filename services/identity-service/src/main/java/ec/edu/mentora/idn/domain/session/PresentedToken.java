package ec.edu.mentora.idn.domain.session;

import java.util.Objects;

/** The session a renewal token belongs to, and whether that token had been used already. */
public record PresentedToken(UserSession session, boolean used) {
  public PresentedToken {
    Objects.requireNonNull(session, "session");
  }
}
