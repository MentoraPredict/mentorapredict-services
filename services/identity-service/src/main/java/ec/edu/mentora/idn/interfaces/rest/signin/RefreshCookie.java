package ec.edu.mentora.idn.interfaces.rest.signin;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The cookie that keeps the renewal token of the web: scripts cannot read it, it only travels over
 * HTTPS and only to the routes of the sessions.
 */
@Component
public class RefreshCookie {
  public static final String NAME = "mentora_refresh";

  private final String path;
  private final String sameSite;
  private final Clock clock = Clock.systemUTC();

  RefreshCookie(
      @Value("${mentora.web.cookie-path:/v1/sessions}") String path,
      @Value("${mentora.web.cookie-same-site:Strict}") String sameSite) {
    this.path = path;
    this.sameSite = sameSite;
  }

  /** The header that stores the token until it stops working. */
  String keep(String token, Instant until) {
    return header(token, Duration.between(clock.instant(), until));
  }

  /** The header that removes the cookie. */
  String remove() {
    return header("", Duration.ZERO);
  }

  private String header(String value, Duration maxAge) {
    return ResponseCookie.from(NAME, value)
        .httpOnly(true)
        .secure(true)
        .sameSite(sameSite)
        .path(path)
        .maxAge(maxAge)
        .build()
        .toString();
  }
}
