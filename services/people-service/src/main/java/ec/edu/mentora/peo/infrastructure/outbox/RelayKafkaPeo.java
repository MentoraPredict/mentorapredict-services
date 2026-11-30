package ec.edu.mentora.peo.infrastructure.outbox;

import java.util.concurrent.TimeUnit;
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

  public RelayKafkaPeo(OutboxEventoPeoAdapter outbox, KafkaTemplate<Object, Object> kafka) {
    this.outbox = outbox;
    this.kafka = kafka;
  }

  @Scheduled(fixedDelayString = "${peo.events.relay-delay-ms:1000}")
  public void publicarPendientes() {
    for (var evento : outbox.pendientes(100)) {
      try {
        kafka
            .send(evento.topic(), evento.tenantId().toString(), evento.payload())
            .get(10, TimeUnit.SECONDS);
        outbox.marcarPublicado(evento.id());
      } catch (Exception error) {
        outbox.registrarFallo(evento.id());
        LOG.warn("No se publicó evento PEO id={}; se reintentará", evento.id(), error);
      }
    }
  }
}
