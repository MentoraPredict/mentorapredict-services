package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
@Import(ContenedoresEventosConfig.class)
class OutboxEventosIT {
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private RegistrarPersonaUseCase personas;
  @Autowired private OutboxEventoPeoAdapter outbox;
  private final UUID tenant = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void negocioYOutboxSeReviertenEnLaMismaTransaccion() {
    TenantContext.set(tenant);
    try {
      transaccion.executeWithoutResult(
          status -> {
            personas.crear(new byte[] {1, 2, 3});
            throw new IllegalStateException("rollback de prueba");
          });
    } catch (IllegalStateException expected) {
      assertThat(expected).hasMessage("rollback de prueba");
    }
    assertThat(cantidadTenant("persona")).isZero();
    assertThat(outbox.pendientes(100)).isEmpty();
  }

  private int cantidadTenant(String tabla) {
    return java.util.Objects.requireNonNull(
        transaccion.execute(
            status -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              return java.util.Objects.requireNonNull(
                  jdbc.queryForObject("select count(*) from " + tabla, Integer.class));
            }));
  }
}
