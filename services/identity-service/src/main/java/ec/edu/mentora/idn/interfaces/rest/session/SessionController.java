package ec.edu.mentora.idn.interfaces.rest.session;

import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.SessionsApi;
import ec.edu.mentora.idn.interfaces.rest.model.SessionRevocationResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter that ends the sessions of a user of the institution of the administrator. */
@RestController
public class SessionController implements SessionsApi {
  private final RevokeUserSessionsUseCase revoke;

  public SessionController(RevokeUserSessionsUseCase revoke) {
    this.revoke = revoke;
  }

  @Override
  public ResponseEntity<SessionRevocationResponse> revokeUserSessions(UUID userId) {
    RevokeUserSessionsResult result = revoke.execute(TenantContext.require(), userId);
    return switch (result.status()) {
      case REVOKED ->
          ResponseEntity.ok(
              new SessionRevocationResponse(
                  userId,
                  OffsetDateTime.ofInstant(
                      Objects.requireNonNull(result.revokedAt()), ZoneOffset.UTC)));
      case USER_NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }
}
