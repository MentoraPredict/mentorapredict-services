package ec.edu.mentora.peo;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.peo.infrastructure.outbox.RelayKafkaPeo;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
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
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker caído")));

    new RelayKafkaPeo(outbox, kafka).publicarPendientes();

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
