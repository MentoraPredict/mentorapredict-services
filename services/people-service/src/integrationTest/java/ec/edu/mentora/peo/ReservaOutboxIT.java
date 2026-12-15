package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=4")
class ReservaOutboxIT {
  @Autowired private OutboxEventoPeoAdapter outbox;
  @Autowired private TransactionTemplate transaccion;

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void dosRelaysNoReservanElMismoEventoYElFalloNoBloqueaElSiguiente() throws Exception {
    UUID tenant = UUID.randomUUID();
    TenantContext.set(tenant);
    transaccion.executeWithoutResult(
        estado -> {
          outbox.registrar(EventoOutboxPrueba.crear(UUID.randomUUID(), tenant));
          outbox.registrar(EventoOutboxPrueba.crear(UUID.randomUUID(), tenant));
        });
    UUID reservaA = UUID.randomUUID();
    UUID reservaB = UUID.randomUUID();
    var inicio = new CountDownLatch(1);
    try (var ejecutor = Executors.newFixedThreadPool(2)) {
      var a =
          ejecutor.submit(
              () -> {
                inicio.await();
                return outbox.reservar(reservaA, 120);
              });
      var b =
          ejecutor.submit(
              () -> {
                inicio.await();
                return outbox.reservar(reservaB, 120);
              });
      inicio.countDown();
      var eventoA = a.get(10, TimeUnit.SECONDS).orElseThrow();
      var eventoB = b.get(10, TimeUnit.SECONDS).orElseThrow();
      assertThat(eventoA.id()).isNotEqualTo(eventoB.id());
      assertThat(outbox.confirmarReserva(eventoA.id(), reservaB)).isFalse();
      assertThat(outbox.fallarReserva(eventoA.id(), reservaA)).isTrue();
      assertThat(outbox.confirmarReserva(eventoB.id(), reservaB)).isTrue();
      UUID siguienteReserva = UUID.randomUUID();
      var siguiente = outbox.reservar(siguienteReserva, 120);
      assertThat(siguiente.map(evento -> evento.id().equals(eventoA.id())).orElse(false)).isFalse();
      siguiente.ifPresent(evento -> outbox.fallarReserva(evento.id(), siguienteReserva));
    }
  }
}
