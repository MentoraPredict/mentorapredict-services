package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@ContextConfiguration(initializers = PostgresPorRoles.class)
class OutboxConcurrenciaIT {
  @Autowired private CrearPeriodoUseCase crear;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;

  @Test
  void activacionesCompetidorasProducenUnSoloEvento() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID id = crearPeriodo(tenant);
    var inicio = new CountDownLatch(1);
    var ejecucion = Executors.newFixedThreadPool(2);
    try {
      var primero =
          ejecucion.submit(
              () -> {
                activar(tenant, id, inicio);
                return null;
              });
      var segundo =
          ejecucion.submit(
              () -> {
                activar(tenant, id, inicio);
                return null;
              });
      inicio.countDown();
      int exitos = 0;
      for (var tarea : java.util.List.of(primero, segundo)) {
        try {
          tarea.get(10, TimeUnit.SECONDS);
          exitos++;
        } catch (ExecutionException error) {
          assertThat(error.getCause()).isInstanceOf(RuntimeException.class);
        }
      }
      assertThat(exitos).isEqualTo(1);
      comprobarEvento(tenant, id);
    } finally {
      ejecucion.shutdownNow();
      assertThat(ejecucion.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private UUID crearPeriodo(UUID tenant) {
    TenantContext.set(tenant);
    UUID id;
    try {
      id =
          crear
              .crear(
                  new CrearPeriodoCommand(
                      "C", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31")))
              .id();
    } finally {
      TenantContext.clear();
    }
    return id;
  }

  private void comprobarEvento(UUID tenant, UUID id) {
    TenantContext.set(tenant);
    try {
      Long cantidad =
          tx.execute(
              estado -> {
                jdbc.queryForObject(
                    "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
                return java.util.Objects.requireNonNull(
                    jdbc.queryForObject(
                        "select count(*) from aca_outbox where aggregate_id = ?", Long.class, id));
              });
      assertThat(cantidad).isEqualTo(1L);
    } finally {
      TenantContext.clear();
    }
  }

  private void activar(UUID tenant, UUID id, CountDownLatch inicio) throws InterruptedException {
    if (!inicio.await(10, TimeUnit.SECONDS)) {
      throw new IllegalStateException("timeout");
    }
    TenantContext.set(tenant);
    try {
      activar.activar(id, 0);
    } finally {
      TenantContext.clear();
    }
  }
}
