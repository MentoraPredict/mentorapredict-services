package ec.edu.mentora.peo.infrastructure.outbox;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    name = "peo.events.relay-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class RelayKafkaPeo {
  private static final Logger LOG = LoggerFactory.getLogger(RelayKafkaPeo.class);
  private final OutboxEventoPeoAdapter outbox;
  private final KafkaTemplate<Object, Object> kafka;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "Spring manages the shared KafkaTemplate; retaining it preserves its configured producer and publication behavior.")
  public RelayKafkaPeo(OutboxEventoPeoAdapter outbox, KafkaTemplate<Object, Object> kafka) {
    this.outbox = outbox;
    this.kafka = kafka;
  }

  @Scheduled(fixedDelayString = "${peo.events.relay-delay-ms:1000}")
  public void publicarPendientes() {
    for (int cantidad = 0; cantidad < 1000; cantidad++) {
      UUID reserva = UUID.randomUUID();
      var pendiente = outbox.reservar(reserva, 120);
      if (pendiente.isEmpty()) {
        return;
      }
      var evento = pendiente.get();
      try {
        kafka
            .send(evento.topic(), evento.tenantId().toString(), evento.payload())
            .get(10, TimeUnit.SECONDS);
        if (!outbox.confirmarReserva(evento.id(), reserva)) {
          LOG.warn("La reserva del evento PEO id={} ya no pertenece a este relay", evento.id());
        }
      } catch (InterruptedException error) {
        outbox.fallarReserva(evento.id(), reserva);
        Thread.currentThread().interrupt();
        return;
      } catch (ExecutionException | TimeoutException | RuntimeException error) {
        outbox.fallarReserva(evento.id(), reserva);
        LOG.warn("No se publicó evento PEO id={}; se reintentará", evento.id());
      }
    }
  }
}
