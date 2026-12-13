package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.peo.infrastructure.outbox.RelayKafkaPeo;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

class RelayKafkaPeoTest {
  @Test
  void conservaEventoPendienteSiKafkaFallaParaReintentar() {
    OutboxEventoPeoAdapter outbox = mock(OutboxEventoPeoAdapter.class);
    @SuppressWarnings("unchecked")
    KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
    UUID id = UUID.randomUUID();
    UUID tenant = UUID.randomUUID();
    String payload = "jwt-sintetico credencial-sintetica payload-privado";
    when(outbox.reservar(any(), eq(120)))
        .thenReturn(
            Optional.of(
                new OutboxEventoPeoAdapter.EventoPendiente(id, tenant, "mp.b.persona.v1", payload)))
        .thenReturn(Optional.empty());
    when(kafka.send("mp.b.persona.v1", tenant.toString(), payload))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException(payload)));

    Logger logger = (Logger) LoggerFactory.getLogger(RelayKafkaPeo.class);
    ListAppender<ILoggingEvent> registros = new ListAppender<>();
    registros.start();
    logger.addAppender(registros);
    try {
      new RelayKafkaPeo(outbox, kafka).publicarPendientes();
      assertThat(registros.list).hasSize(1);
      assertThat(registros.list.get(0).getFormattedMessage())
          .contains(id.toString())
          .doesNotContain("jwt-sintetico", "credencial-sintetica", "payload-privado");
      assertThat(registros.list.get(0).getThrowableProxy()).isNull();
    } finally {
      logger.detachAppender(registros);
      registros.stop();
    }

    verify(outbox).fallarReserva(eq(id), any());
    verify(outbox, never()).confirmarReserva(eq(id), any());
  }

  @Test
  void confirmaSoloLuegoDeRecibirAckDelBroker() throws Exception {
    OutboxEventoPeoAdapter outbox = mock(OutboxEventoPeoAdapter.class);
    @SuppressWarnings("unchecked")
    KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
    UUID id = UUID.randomUUID();
    UUID tenant = UUID.randomUUID();
    when(outbox.reservar(any(), eq(120)))
        .thenReturn(
            Optional.of(
                new OutboxEventoPeoAdapter.EventoPendiente(id, tenant, "mp.b.persona.v1", "{}")))
        .thenReturn(Optional.empty());
    when(outbox.confirmarReserva(eq(id), any())).thenReturn(true);
    @SuppressWarnings("unchecked")
    CompletableFuture<SendResult<Object, Object>> ack = mock(CompletableFuture.class);
    when(kafka.send("mp.b.persona.v1", tenant.toString(), "{}")).thenReturn(ack);
    when(ack.get(10, TimeUnit.SECONDS)).thenReturn(null);

    new RelayKafkaPeo(outbox, kafka).publicarPendientes();

    var orden = inOrder(ack, outbox);
    orden.verify(ack).get(10, TimeUnit.SECONDS);
    orden.verify(outbox).confirmarReserva(eq(id), any());
  }

  @Test
  void reintentaElMismoEventoSinCambiarSuContenido() {
    OutboxEventoPeoAdapter outbox = mock(OutboxEventoPeoAdapter.class);
    @SuppressWarnings("unchecked")
    KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
    UUID id = UUID.randomUUID();
    UUID tenant = UUID.randomUUID();
    String payload = "{\"id\":\"" + id + "\"}";
    var evento = new OutboxEventoPeoAdapter.EventoPendiente(id, tenant, "mp.b.persona.v1", payload);
    when(outbox.reservar(any(), eq(120)))
        .thenReturn(Optional.of(evento))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(evento))
        .thenReturn(Optional.empty());
    when(kafka.send("mp.b.persona.v1", tenant.toString(), payload))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("fallo")))
        .thenReturn(CompletableFuture.completedFuture(null));
    when(outbox.confirmarReserva(eq(id), any())).thenReturn(true);
    var relay = new RelayKafkaPeo(outbox, kafka);
    relay.publicarPendientes();
    relay.publicarPendientes();
    verify(kafka, times(2)).send("mp.b.persona.v1", tenant.toString(), payload);
    verify(outbox).fallarReserva(eq(id), any());
    verify(outbox).confirmarReserva(eq(id), any());
  }
}
