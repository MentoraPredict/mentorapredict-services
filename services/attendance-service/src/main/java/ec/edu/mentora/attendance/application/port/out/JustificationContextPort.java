package ec.edu.mentora.attendance.application.port.out;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import java.time.Instant;
import java.util.UUID;

public interface JustificationContextPort {
  Actor currentActor();

  Instant now();

  UUID newId();
}
