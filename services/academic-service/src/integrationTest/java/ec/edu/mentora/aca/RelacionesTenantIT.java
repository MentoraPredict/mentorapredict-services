package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Composite foreign keys prevent cross-tenant academic relationships. */
@PruebaDeIntegracion
class RelacionesTenantIT {
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;

  @Test
  void grupoNoPuedeReferenciarUnCursoDeOtraInstitucion() {
    UUID tenantA = UUID.randomUUID();
    UUID tenantB = UUID.randomUUID();
    UUID nivelId = UUID.randomUUID();
    UUID cursoId = UUID.randomUUID();
    UUID periodoId = UUID.randomUUID();
    UUID grupoId = UUID.randomUUID();
    enTenant(
        tenantA,
        () -> {
          jdbc.update(
              "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) values (?, ?, 'EGB', 'Educación General Básica', 1, 'ACTIVO')",
              tenantA,
              nivelId);
          jdbc.update(
              "insert into grado_curso (tenant_id, id, nivel_id, codigo, nombre, orden, estado) values (?, ?, ?, 'OCTAVO', 'Octavo', 1, 'ACTIVO')",
              tenantA,
              cursoId,
              nivelId);
          jdbc.update(
              "insert into periodo_academico (tenant_id, id, codigo, nombre, fecha_inicio, fecha_fin, estado) values (?, ?, '2026-A', 'Periodo 2026-A', date '2026-09-01', date '2027-06-30', 'PLANIFICADO')",
              tenantA,
              periodoId);
        });

    assertThatThrownBy(
            () ->
                enTenant(
                    tenantB,
                    () ->
                        jdbc.update(
                            "insert into paralelo_grupo (tenant_id, id, periodo_id, curso_id, codigo, capacidad, ocupados, estado) values (?, ?, ?, ?, 'A', 30, 0, 'PLANIFICADO')",
                            tenantB,
                            grupoId,
                            periodoId,
                            cursoId)))
        .isInstanceOf(DataAccessException.class);
  }

  private void enTenant(UUID tenant, Runnable trabajo) {
    transaccion.executeWithoutResult(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          trabajo.run();
        });
  }
}
