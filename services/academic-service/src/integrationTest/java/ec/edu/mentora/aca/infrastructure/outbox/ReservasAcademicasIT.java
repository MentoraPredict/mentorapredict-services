package ec.edu.mentora.aca.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.PostgresGrpcPrueba;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    properties = {
      "aca.events.relay-enabled=true",
      "aca.events.topic=aca-test-only",
      "aca.events.relay-delay-ms=3600000"
    })
@ContextConfiguration(initializers = PostgresGrpcPrueba.class)
@Import(ReservasAcademicasIT.Config.class)
class ReservasAcademicasIT {
  @Autowired private CrearPeriodoUseCase crear;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private CerrarPeriodoUseCase cerrar;
  @Autowired private ReservasAcademicasJdbc reservas;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;

  @Test
  void reservaMasAntiguoRechazaTokenObsoletoYRecuperaVencido() {
    UUID tenant = UUID.randomUUID();
    TenantContext.set(tenant);
    try {
      var periodo =
          crear.crear(
              new CrearPeriodoCommand(
                  "P", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31")));
      var activo = activar.activar(periodo.id(), 0);
      cerrar.ejecutar(periodo.id(), activo.version());
      UUID primerToken = UUID.randomUUID();
      var primero = reservas.reservar(primerToken, 120).orElseThrow();
      assertThat(primero.tipo()).isEqualTo("PeriodoActivado");
      assertThat(reservas.reservar(UUID.randomUUID(), 120)).isEmpty();
      assertThat(reservas.confirmar(primero.id(), UUID.randomUUID())).isFalse();
      vencer(tenant, primero.id());
      assertThat(reservas.confirmar(primero.id(), primerToken)).isFalse();
      UUID segundoToken = UUID.randomUUID();
      var repetido = reservas.reservar(segundoToken, 120).orElseThrow();
      assertThat(repetido.id()).isEqualTo(primero.id());
      assertThat(reservas.confirmar(repetido.id(), segundoToken)).isTrue();
      assertThat(reservas.reservar(UUID.randomUUID(), 120).orElseThrow().tipo())
          .isEqualTo("PeriodoCerrado");
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void falloDePublicacionLiberaReservaConReintentoEIdEstable() {
    UUID tenant = UUID.randomUUID();
    TenantContext.set(tenant);
    try {
      var periodo =
          crear.crear(
              new CrearPeriodoCommand(
                  "P", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31")));
      activar.activar(periodo.id(), 0);
      var primero = reservas.reservar(UUID.randomUUID(), 120).orElseThrow();
      assertThat(reservas.fallar(primero.id(), primero.reserva(), 30)).isTrue();
      assertThat(reservas.reservar(UUID.randomUUID(), 120)).isEmpty();
      tx.executeWithoutResult(
          estado -> {
            jdbc.queryForObject(
                "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
            jdbc.update(
                "update aca_outbox set retry_after = clock_timestamp() - interval '1 second' where"
                    + " event_id = ?",
                primero.id());
          });
      var repetido = reservas.reservar(UUID.randomUUID(), 120).orElseThrow();
      assertThat(repetido.id()).isEqualTo(primero.id());
      assertThat(reservas.confirmar(primero.id(), primero.reserva())).isFalse();
      assertThat(reservas.confirmar(repetido.id(), repetido.reserva())).isTrue();
    } finally {
      TenantContext.clear();
    }
  }

  private void vencer(UUID tenant, UUID evento) {
    tx.executeWithoutResult(
        estado -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          jdbc.update(
              "update aca_outbox set reserved_until = clock_timestamp() - interval '1 second' where"
                  + " event_id = ?",
              evento);
        });
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Config {
    @Bean
    TenantsRelayAcademico tenantsRelayAcademico() {
      return List::of;
    }
  }
}
