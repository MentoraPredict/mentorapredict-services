package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.model.RefreshTokenRequest;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * The renewal token of a request and which kind of application sent it: the mobile one writes it in
 * the body, which no other site can forge, and the web one sends its cookie.
 */
record PresentedRefreshToken(String token, SessionClient client) {

  /** Empty when the request carries no token. */
  static Optional<PresentedRefreshToken> read(
      @Nullable String csrfHeader, @Nullable String cookie, @Nullable RefreshTokenRequest body) {
    String written = body == null ? null : body.getRefreshToken();
    if (written != null) {
      return Optional.of(new PresentedRefreshToken(written, SessionClient.MOBILE));
    }
    if (cookie == null || cookie.isEmpty()) {
      return Optional.empty();
    }
    requireCsrfHeader(csrfHeader);
    return Optional.of(new PresentedRefreshToken(cookie, SessionClient.WEB));
  }

  /**
   * A browser sends cookies by itself, but only a page of an allowed origin can add a header of its
   * own: without it the request could come from any site.
   */
  static void requireCsrfHeader(@Nullable String value) {
    if (value == null || value.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The X-Mentora-CSRF header is due");
    }
  }

  /** The token is a credential, so it is never printed. */
  @Override
  public String toString() {
    return "PresentedRefreshToken[client=" + client + "]";
  }
}
