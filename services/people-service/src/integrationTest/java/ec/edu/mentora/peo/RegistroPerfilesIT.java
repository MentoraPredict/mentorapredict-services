package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
@TestPropertySource(properties = "peo.events.relay-enabled=false")
class RegistroPerfilesIT {
  @Autowired private RegistrarPersonaUseCase personas;
  @Autowired private RegistrarPerfilEstudianteUseCase estudiantes;
  @Autowired private OutboxEventoPeoAdapter outbox;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private JdbcTemplate jdbc;

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void rollbackReviertePerfilYEventoEnLaMismaTransaccion() {
    UUID tenant = UUID.randomUUID();
    TenantContext.set(tenant);
    UUID persona = personas.crear(new byte[] {1, 2, 3}).id();

    assertThatThrownBy(
            () ->
                transaccion.executeWithoutResult(
                    estado -> {
                      estudiantes.registrar(persona, "EST-ROLLBACK");
                      throw new IllegalStateException("rollback de prueba");
                    }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("rollback de prueba");

    Integer perfiles =
        transaccion.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              return Objects.requireNonNull(
                  jdbc.queryForObject(
                      "select count(*) from perfil_estudiante where persona_id = ?",
                      Integer.class,
                      persona));
            });
    assertThat(Objects.requireNonNull(perfiles)).isZero();
    assertThat(outbox.pendientes(100))
        .noneMatch(
            evento ->
                evento.tenantId().equals(tenant)
                    && evento.payload().contains("EVT-PEO-PerfilEstudianteRegistrado"));
  }
}
