package ec.edu.mentora.assignment.infrastructure.persistence;

import ec.edu.mentora.assignment.application.port.out.ProyeccionRepository;
import ec.edu.mentora.assignment.domain.AulaProyectada;
import ec.edu.mentora.assignment.domain.UnidadProyectada;
import ec.edu.mentora.assignment.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the AUL projections consumed through Kafka. */
@Repository
public class ProyeccionJooqRepository implements ProyeccionRepository {

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public ProyeccionJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<UnidadProyectada> buscarUnidad(UUID unidadId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select unidad_id, aula_id, titulo, orden, publicada_en"
                    + " from asg.unidad_proyeccion where tenant_id = ? and unidad_id = ?",
                tenantId,
                unidadId);
    if (fila == null) {
      return Optional.empty();
    }
    OffsetDateTime publicada = fila.get("publicada_en", OffsetDateTime.class);
    if (publicada == null) {
      throw new IllegalStateException("The projected unit timestamp is required");
    }
    return Optional.of(
        new UnidadProyectada(
            fila.get("unidad_id", UUID.class),
            fila.get("aula_id", UUID.class),
            fila.get("titulo", String.class),
            fila.get("orden", Integer.class),
            publicada.toInstant()));
  }

  @Override
  public void guardarUnidad(UnidadProyectada unidad) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "insert into asg.unidad_proyeccion"
                + " (tenant_id, unidad_id, aula_id, titulo, orden, publicada_en)"
                + " values (?, ?, ?, ?, ?, cast(? as timestamptz))"
                + " on conflict (tenant_id, unidad_id) do update set"
                + " aula_id = excluded.aula_id, titulo = excluded.titulo,"
                + " orden = excluded.orden, publicada_en = excluded.publicada_en,"
                + " actualizado_en = now()",
            tenantId,
            unidad.unidadId(),
            unidad.aulaId(),
            unidad.titulo(),
            unidad.orden(),
            TenantSql.hora(unidad.publicadaEn()));
  }

  @Override
  public Optional<AulaProyectada> buscarAula(UUID aulaId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select aula_id, docente_id, nombre, estado from asg.aula_proyeccion"
                    + " where tenant_id = ? and aula_id = ?",
                tenantId,
                aulaId);
    if (fila == null) {
      return Optional.empty();
    }
    return Optional.of(
        new AulaProyectada(
            fila.get("aula_id", UUID.class),
            fila.get("docente_id", UUID.class),
            fila.get("nombre", String.class),
            fila.get("estado", String.class)));
  }

  @Override
  public void guardarAula(AulaProyectada aula) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "insert into asg.aula_proyeccion"
                + " (tenant_id, aula_id, docente_id, nombre, estado, actualizada_en)"
                + " values (?, ?, ?, ?, ?, cast(? as timestamptz))"
                + " on conflict (tenant_id, aula_id) do update set"
                + " docente_id = excluded.docente_id, nombre = excluded.nombre,"
                + " estado = excluded.estado, actualizada_en = excluded.actualizada_en",
            tenantId,
            aula.aulaId(),
            aula.docenteId(),
            aula.nombre(),
            aula.estado(),
            TenantSql.hora(Instant.now()));
  }

  @Override
  public void marcarAulaCerrada(UUID aulaId, Instant cerradaEn) {
    UUID tenantId = TenantContext.require();
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "update asg.aula_proyeccion set estado = 'ARCHIVADA',"
                + " actualizada_en = cast(? as timestamptz)"
                + " where tenant_id = ? and aula_id = ?",
            TenantSql.hora(cerradaEn),
            tenantId,
            aulaId);
  }
}
