package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Exercises forced row security using the restricted application role. */
@PruebaDeIntegracion
class AislamientoRlsIT {
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;

  @Test
  void noExponeFilasDeOtroTenantYRechazaInsertarConTenantAjeno() {
    UUID tenantA = UUID.randomUUID();
    UUID tenantB = UUID.randomUUID();
    UUID nivelId = UUID.randomUUID();
    enTenant(
        tenantA,
        () ->
            jdbc.update(
                "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) values (?, ?, 'EGB', 'Educación General Básica', 1, 'ACTIVO')",
                tenantA,
                nivelId));

    assertThat(contarNivelEnTenant(tenantA)).isEqualTo(1);
    assertThat(contarNivelEnTenant(tenantB)).isZero();
    assertThatThrownBy(
            () ->
                enTenant(
                    tenantA,
                    () ->
                        jdbc.update(
                            "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) values (?, ?, 'BACH', 'Bachillerato', 2, 'ACTIVO')",
                            tenantB,
                            UUID.randomUUID())))
        .isInstanceOf(DataAccessException.class);
  }

  private int contarNivelEnTenant(UUID tenant) {
    return transaccion.execute(
        status -> {
          establecerTenant(tenant);
          return java.util.Objects.requireNonNull(
              jdbc.queryForObject("select count(*) from nivel_educativo", Integer.class));
        });
  }

  private void enTenant(UUID tenant, Runnable trabajo) {
    transaccion.executeWithoutResult(
        status -> {
          establecerTenant(tenant);
          trabajo.run();
        });
  }

  private void establecerTenant(UUID tenant) {
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
  }
}
