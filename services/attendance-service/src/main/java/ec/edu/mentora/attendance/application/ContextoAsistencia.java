package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.ActorProvider;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Authenticated context of one attendance request.
 *
 * <p>The institution always comes from the validated token. A tenant declared by an adapter (for
 * example the legacy {@code X-Tenant-Id} header) is only accepted when it matches the token; it can
 * never select another institution.
 */
@Component
public class ContextoAsistencia {

  private final ActorProvider actors;
  private final AutorizacionAsistencia autorizacion;
  private final ClockProvider clock;
  private final IdGenerator ids;

  public ContextoAsistencia(
      ActorProvider actors,
      AutorizacionAsistencia autorizacion,
      ClockProvider clock,
      IdGenerator ids) {
    this.actors = actors;
    this.autorizacion = autorizacion;
    this.clock = clock;
    this.ids = ids;
  }

  public Actor actor(@Nullable UUID declaredTenantId) {
    Actor actor = actors.currentActor();
    if (declaredTenantId != null && !declaredTenantId.equals(actor.tenantId())) {
      throw new SecurityException("The declared tenant does not match the authenticated token");
    }
    return actor;
  }

  public Instant now() {
    return clock.clock().instant();
  }

  public UUID newId() {
    return ids.newId();
  }

  public AutorizacionAsistencia autorizacion() {
    return autorizacion;
  }
}
