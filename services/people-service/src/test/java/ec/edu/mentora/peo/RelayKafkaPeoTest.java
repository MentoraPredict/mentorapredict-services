package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.peo.infrastructure.outbox.RelayKafkaPeo;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

class RelayKafkaPeoTest {
  @Test
  void conservaEventoPendienteSiKafkaFallaParaReintentar() {
    OutboxEventoPeoAdapter outbox = mock(OutboxEventoPeoAdapter.class);
    @SuppressWarnings("unchecked")
    KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
    UUID id = UUID.randomUUID();
    UUID tenant = UUID.randomUUID();
    when(outbox.pendientes(100))
        .thenReturn(
            new OutboxEventoPeoAdapter.EventoPendiente[] {
              new OutboxEventoPeoAdapter.EventoPendiente(id, tenant, "mp.b.persona.v1", "{}")
            });
    when(kafka.send("mp.b.persona.v1", tenant.toString(), "{}"))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("datos-sensibles")));

    Logger logger = (Logger) LoggerFactory.getLogger(RelayKafkaPeo.class);
    ListAppender<ILoggingEvent> registros = new ListAppender<>();
    registros.start();
    logger.addAppender(registros);
    try {
      new RelayKafkaPeo(outbox, kafka).publicarPendientes();
      assertThat(registros.list).hasSize(1);
      assertThat(registros.list.get(0).getFormattedMessage())
          .contains(id.toString())
          .doesNotContain("datos-sensibles");
      assertThat(registros.list.get(0).getThrowableProxy()).isNull();
    } finally {
      logger.detachAppender(registros);
      registros.stop();
    }

    verify(outbox).registrarFallo(id);
    verify(outbox, never()).marcarPublicado(id);
  }

  @Test
  void confirmaSoloLuegoDeRecibirAckDelBroker() {
    OutboxEventoPeoAdapter outbox = mock(OutboxEventoPeoAdapter.class);
    @SuppressWarnings("unchecked")
    KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
    UUID id = UUID.randomUUID();
    UUID tenant = UUID.randomUUID();
    when(outbox.pendientes(100))
        .thenReturn(
            new OutboxEventoPeoAdapter.EventoPendiente[] {
              new OutboxEventoPeoAdapter.EventoPendiente(id, tenant, "mp.b.persona.v1", "{}")
            });
    when(kafka.send("mp.b.persona.v1", tenant.toString(), "{}"))
        .thenReturn(CompletableFuture.completedFuture(null));

    new RelayKafkaPeo(outbox, kafka).publicarPendientes();

    verify(outbox).marcarPublicado(id);
  }
}
