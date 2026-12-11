package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.port.out.RelacionAcademicaPort;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * Reads the academic relationship projection shared with module B.
 *
 * <p>The projection is local and tenant-scoped; a missing row denies the operation.
 */
@Repository
class RelacionAcademicaJooqRepository implements RelacionAcademicaPort {

  private final DSLContext sql;

  RelacionAcademicaJooqRepository(DSLContext sql) {
    this.sql = sql;
  }

  @Override
  public boolean docenteAsignado(UUID aulaId, UUID docenteId) {
    return exists(
        """
        select 1 from aula_docente
        where tenant_id = ? and aula_id = ? and docente_id = ? and vigente
        """,
        aulaId,
        docenteId);
  }

  @Override
  public boolean estudianteMatriculado(UUID aulaId, UUID estudianteId) {
    return exists(
        """
        select 1 from aula_estudiante
        where tenant_id = ? and aula_id = ? and estudiante_id = ? and vigente
        """,
        aulaId,
        estudianteId);
  }

  @Override
  public boolean representanteVinculado(UUID representanteId, UUID estudianteId) {
    return exists(
        """
        select 1 from representante_estudiante
        where tenant_id = ? and representante_id = ? and estudiante_id = ? and vigente
        """,
        representanteId,
        estudianteId);
  }

  @Override
  public boolean representanteTieneEstudianteEnAula(UUID representanteId, UUID aulaId) {
    return exists(
        """
        select 1
        from representante_estudiante r
        join aula_estudiante e
          on e.tenant_id = r.tenant_id and e.estudiante_id = r.estudiante_id
        where r.tenant_id = ? and r.representante_id = ? and e.aula_id = ?
          and r.vigente and e.vigente
        """,
        representanteId,
        aulaId);
  }

  @Override
  public Set<UUID> estudiantesRepresentados(UUID representanteId) {
    UUID tenantId = TenantContext.require();
    List<UUID> ids =
        TenantSql.enTenant(sql, tenantId)
            .fetch(
                """
                select estudiante_id from representante_estudiante
                where tenant_id = ? and representante_id = ? and vigente
                """,
                tenantId,
                representanteId)
            .getValues("estudiante_id", UUID.class);
    return Set.copyOf(ids);
  }

  private boolean exists(String query, UUID first, UUID second) {
    UUID tenantId = TenantContext.require();
    return TenantSql.enTenant(sql, tenantId).fetchOne(query, tenantId, first, second) != null;
  }
}
