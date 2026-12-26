package ec.edu.mentora.content.infrastructure.persistence;

import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import ec.edu.mentora.content.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the file projection. It stores no bytes, bucket or object path. */
@Repository
public class ReferenciaArchivoJooqRepository implements ReferenciaArchivoRepository {

  private static final String COLUMNAS =
      "tenant_id, archivo_id, estado, tipo_mime, tamano_bytes, actualizado_en";

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public ReferenciaArchivoJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<ReferenciaArchivo> buscar(UUID archivoId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select "
                    + COLUMNAS
                    + " from cnt.referencia_archivo"
                    + " where tenant_id = ? and archivo_id = ?",
                tenantId,
                archivoId);
    return Optional.ofNullable(fila).map(ReferenciaArchivoJooqRepository::mapear);
  }

  @Override
  public void guardar(ReferenciaArchivo referencia) {
    UUID tenantId = TenantContext.require();
    if (!referencia.tenantId().equals(tenantId)) {
      throw new IllegalArgumentException(
          "The file reference does not belong to the request tenant");
    }
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "insert into cnt.referencia_archivo ("
                + COLUMNAS
                + ")"
                + " values (?, ?, ?, ?, ?, cast(? as timestamptz))"
                + " on conflict (tenant_id, archivo_id) do update set"
                + " estado = excluded.estado, tipo_mime = excluded.tipo_mime,"
                + " tamano_bytes = excluded.tamano_bytes, actualizado_en = excluded.actualizado_en",
            referencia.tenantId(),
            referencia.archivoId(),
            referencia.estado().name(),
            referencia.tipoMime(),
            referencia.tamanoBytes(),
            TenantSql.hora(referencia.actualizadoEn()));
  }

  private static ReferenciaArchivo mapear(Record fila) {
    OffsetDateTime actualizado = fila.get("actualizado_en", OffsetDateTime.class);
    if (actualizado == null) {
      throw new IllegalStateException("The file projection timestamp is required");
    }
    return new ReferenciaArchivo(
        fila.get("tenant_id", UUID.class),
        fila.get("archivo_id", UUID.class),
        EstadoArchivo.valueOf(fila.get("estado", String.class)),
        fila.get("tipo_mime", String.class),
        fila.get("tamano_bytes", Long.class),
        actualizado.toInstant());
  }
}
