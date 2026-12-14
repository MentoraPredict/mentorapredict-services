package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.port.out.ProyeccionRelaciones;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * jOOQ adapter of the relationship projections.
 *
 * <p>Every statement is an upsert keyed by the natural identity of the event, and it is applied
 * only when the event time is not older than the stored one. A duplicate or an out-of-order event
 * therefore cannot reactivate a link that a newer event already deactivated.
 */
@Repository
public class JooqProyeccionRelaciones implements ProyeccionRelaciones {

  private static final String DOCENTE =
      """
      insert into aula_docente (tenant_id, aula_id, docente_id, vigente, actualizado_en)
      values (?, ?, ?, true, cast(? as timestamptz))
      on conflict (tenant_id, aula_id, docente_id) do update
      set vigente = true, actualizado_en = excluded.actualizado_en
      where excluded.actualizado_en >= aula_docente.actualizado_en
      """;

  private static final String MATRICULAR =
      """
      insert into aula_estudiante (tenant_id, aula_id, estudiante_id, vigente, actualizado_en)
      values (?, ?, ?, true, cast(? as timestamptz))
      on conflict (tenant_id, aula_id, estudiante_id) do update
      set vigente = true, actualizado_en = excluded.actualizado_en
      where excluded.actualizado_en >= aula_estudiante.actualizado_en
      """;

  private static final String RETIRAR =
      """
      insert into aula_estudiante (tenant_id, aula_id, estudiante_id, vigente, actualizado_en)
      values (?, ?, ?, false, cast(? as timestamptz))
      on conflict (tenant_id, aula_id, estudiante_id) do update
      set vigente = false, actualizado_en = excluded.actualizado_en
      where excluded.actualizado_en >= aula_estudiante.actualizado_en
      """;

  private static final String VINCULAR =
      """
      insert into representante_estudiante
        (tenant_id, representante_id, estudiante_id, vinculo_id, vigente, actualizado_en)
      values (?, ?, ?, ?, true, cast(? as timestamptz))
      on conflict (tenant_id, representante_id, estudiante_id) do update
      set vinculo_id = excluded.vinculo_id,
          vigente = true,
          actualizado_en = excluded.actualizado_en
      where excluded.actualizado_en > representante_estudiante.actualizado_en
      """;

  private static final String REVOCAR =
      """
      insert into representante_estudiante
        (tenant_id, representante_id, estudiante_id, vinculo_id, vigente, actualizado_en)
      values (?, ?, ?, ?, false, cast(? as timestamptz))
      on conflict (tenant_id, representante_id, estudiante_id) do update
      set vigente = false, actualizado_en = excluded.actualizado_en
      where excluded.actualizado_en >= representante_estudiante.actualizado_en
      """;

  private final DSLContext sql;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public JooqProyeccionRelaciones(DSLContext sql) {
    this.sql = sql;
  }

  @Override
  public void docenteDeAula(UUID aulaId, UUID docenteId, Instant creadaEn) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(sql, tenantId)
        .execute(DOCENTE, tenantId, aulaId, docenteId, Timestamp.from(creadaEn));
  }

  @Override
  public void matricular(UUID aulaId, UUID estudianteId, Instant matriculadoEn) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(sql, tenantId)
        .execute(MATRICULAR, tenantId, aulaId, estudianteId, Timestamp.from(matriculadoEn));
  }

  @Override
  public void retirar(UUID aulaId, UUID estudianteId, Instant retiradoEn) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(sql, tenantId)
        .execute(RETIRAR, tenantId, aulaId, estudianteId, Timestamp.from(retiradoEn));
  }

  @Override
  public void vincular(
      UUID vinculoId, UUID representanteId, UUID estudianteId, Instant ocurridoEn) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(sql, tenantId)
        .execute(
            VINCULAR,
            tenantId,
            representanteId,
            estudianteId,
            vinculoId,
            Timestamp.from(ocurridoEn));
  }

  @Override
  public void revocarVinculo(
      UUID vinculoId, UUID representanteId, UUID estudianteId, Instant ocurridoEn) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(sql, tenantId)
        .execute(
            REVOCAR,
            tenantId,
            representanteId,
            estudianteId,
            vinculoId,
            Timestamp.from(ocurridoEn));
  }
}
