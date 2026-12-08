package ec.edu.mentora.classroom.interfaces.actuator;

import ec.edu.mentora.classroom.application.evento.TopicoAul;
import ec.edu.mentora.classroom.application.replay.ReplayAul;
import ec.edu.mentora.classroom.application.replay.ResultadoReplay;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.Selector;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Operational command that replays an offset range through the normal consumers.
 *
 * <p>It is disabled by default; exposing it is an explicit decision of the operator. Because the
 * inbox of every consumer is idempotent, replaying the same range twice leaves the same state.
 */
@Component
@ConditionalOnProperty(name = "aul.replay.habilitado", havingValue = "true")
@Endpoint(id = "aul-replay")
public class EndpointReplayAul {

  private final ReplayAul replay;

  public EndpointReplayAul(ReplayAul replay) {
    this.replay = replay;
  }

  /** Replays the inclusive offset range of one partition of the given topic. */
  @WriteOperation
  public ResultadoReplay reproducir(
      @Selector String topico, int particion, long desde, long hasta) {
    return replay.reproducir(TopicoAul.desde(topico), particion, desde, hasta);
  }
}
