package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class SqlAislamientoRlsIT {
  @Autowired private PersonaCommandsJdbcAdapter comandos;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;
  private final UUID persona = UUID.randomUUID();
  private final UUID tenantA = UUID.randomUUID();
  private final UUID tenantB = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void sqlDirectoConRolAplicacionNoLeeNiModificaOtraInstitucion() {
    TenantContext.set(tenantA);
    comandos.crear(Persona.registrar(persona, new byte[] {4, 5}));

    assertThat(cuentaPersonaComo(tenantB)).isZero();
    assertThat(modificaPersonaComo(tenantB)).isZero();
    assertThat(cuentaPersonaComo(tenantA)).isEqualTo(1);
  }

  private int cuentaPersonaComo(UUID tenant) {
    return transaccion.execute(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          return java.util.Objects.requireNonNull(
              jdbc.queryForObject(
                  "select count(*) from persona where id = ?", Integer.class, persona));
        });
  }

  private int modificaPersonaComo(UUID tenant) {
    return transaccion.execute(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          return jdbc.update("update persona set estado = 'INACTIVA' where id = ?", persona);
        });
  }
}
