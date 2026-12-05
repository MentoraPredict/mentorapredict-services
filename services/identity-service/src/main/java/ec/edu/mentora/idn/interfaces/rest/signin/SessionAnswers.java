package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.IssuedSession;
import ec.edu.mentora.idn.application.port.in.session.SessionResult;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.interfaces.rest.model.SessionResponse;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** The answers to a sign-in and to a renewal. */
@Component
class SessionAnswers {
  private final RefreshCookie cookie;

  SessionAnswers(RefreshCookie cookie) {
    this.cookie = cookie;
  }

  ResponseEntity<SessionResponse> of(SessionResult result) {
    return switch (result.status()) {
      case OPENED -> opened(Objects.requireNonNull(result.session()));
      case REJECTED -> throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
      case PASSWORD_CHANGE_REQUIRED ->
          throw new ResponseStatusException(
              HttpStatus.FORBIDDEN, "The password is temporary: send a new one with it");
      case PASSWORD_NOT_ACCEPTABLE ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "The new password does not meet the rules");
      case TOO_MANY_ATTEMPTS -> throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
      case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }

  /** The web receives its renewal token only in the cookie, where scripts cannot read it. */
  private ResponseEntity<SessionResponse> opened(IssuedSession session) {
    SessionResponse body =
        new SessionResponse(
            session.accessToken().value(),
            "Bearer",
            session.accessToken().expiresAt().atOffset(ZoneOffset.UTC),
            session.refreshExpiresAt().atOffset(ZoneOffset.UTC));
    if (session.client() == SessionClient.MOBILE) {
      body.setRefreshToken(session.refreshToken());
      return ResponseEntity.ok(body);
    }
    return ResponseEntity.ok()
        .header(
            HttpHeaders.SET_COOKIE, cookie.keep(session.refreshToken(), session.refreshExpiresAt()))
        .body(body);
  }
}
