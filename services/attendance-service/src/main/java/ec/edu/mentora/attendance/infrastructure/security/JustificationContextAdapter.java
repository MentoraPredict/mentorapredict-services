package ec.edu.mentora.attendance.infrastructure.security;

import ec.edu.mentora.attendance.application.port.out.ActorProvider;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.JustificationContextPort;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class JustificationContextAdapter implements JustificationContextPort {
  private final ActorProvider actors;
  private final ClockProvider clock;
  private final IdGenerator ids;

  JustificationContextAdapter(ActorProvider actors, ClockProvider clock, IdGenerator ids) {
    this.actors = actors;
    this.clock = clock;
    this.ids = ids;
  }

  @Override
  public Actor currentActor() {
    return actors.currentActor();
  }

  @Override
  public Instant now() {
    return clock.clock().instant();
  }

  @Override
  public UUID newId() {
    return ids.newId();
  }
}
