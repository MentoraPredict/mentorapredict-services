package ec.edu.mentora.content.infrastructure.persistence;

import ec.edu.mentora.content.application.port.out.VersionContenidoRepository;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.content.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the append-only {@code cnt.version_contenido} table. */
@Repository
public class VersionContenidoJooqRepository implements VersionContenidoRepository {

  private static final String COLUMNAS =
      "tenant_id, id, contenido_id, numero, titulo, descripcion, tipo, contenido_texto, url,"
          + " archivo_id, publicado_por, publicado_en, hash_contenido";

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public VersionContenidoJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public int siguienteNumero(UUID contenidoId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select coalesce(max(numero), 0) + 1 as siguiente from cnt.version_contenido"
                    + " where tenant_id = ? and contenido_id = ?",
                tenantId,
                contenidoId);
    Integer siguiente = fila == null ? null : fila.get("siguiente", Integer.class);
    return siguiente == null ? 1 : siguiente;
  }

  @Override
  public void guardar(VersionContenido version) {
    UUID tenantId = TenantContext.require();
    if (!version.tenantId().equals(tenantId)) {
      throw new IllegalArgumentException("The version does not belong to the request tenant");
    }
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "insert into cnt.version_contenido ("
                + COLUMNAS
                + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as timestamptz), ?)",
            version.tenantId(),
            version.id(),
            version.contenidoId(),
            version.numero(),
            version.titulo(),
            version.descripcion(),
            version.tipo().name(),
            version.contenidoTexto(),
            version.url(),
            version.archivoId(),
            version.publicadoPor(),
            TenantSql.hora(version.publicadoEn()),
            version.hashContenido());
  }

  @Override
  public Optional<VersionContenido> buscarPorId(UUID versionId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select " + COLUMNAS + " from cnt.version_contenido where tenant_id = ? and id = ?",
                tenantId,
                versionId);
    return Optional.ofNullable(fila).map(VersionContenidoJooqRepository::mapear);
  }

  @Override
  public Optional<VersionContenido> buscar(UUID contenidoId, int numero) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select "
                    + COLUMNAS
                    + " from cnt.version_contenido"
                    + " where tenant_id = ? and contenido_id = ? and numero = ?",
                tenantId,
                contenidoId,
                numero);
    return Optional.ofNullable(fila).map(VersionContenidoJooqRepository::mapear);
  }

  @Override
  public List<VersionContenido> listar(UUID contenidoId) {
    UUID tenantId = TenantContext.require();
    return TenantSql.enTenant(dsl, tenantId)
        .fetch(
            "select "
                + COLUMNAS
                + " from cnt.version_contenido where tenant_id = ? and contenido_id = ?"
                + " order by numero",
            tenantId,
            contenidoId)
        .map(VersionContenidoJooqRepository::mapear);
  }

  private static VersionContenido mapear(Record fila) {
    OffsetDateTime publicado = fila.get("publicado_en", OffsetDateTime.class);
    if (publicado == null) {
      throw new IllegalStateException("The publication timestamp of a version is required");
    }
    return new VersionContenido(
        fila.get("id", UUID.class),
        fila.get("tenant_id", UUID.class),
        fila.get("contenido_id", UUID.class),
        fila.get("numero", Integer.class),
        fila.get("titulo", String.class),
        fila.get("descripcion", String.class),
        TipoContenido.valueOf(fila.get("tipo", String.class)),
        fila.get("contenido_texto", String.class),
        fila.get("url", String.class),
        fila.get("archivo_id", UUID.class),
        fila.get("publicado_por", UUID.class),
        publicado.toInstant(),
        fila.get("hash_contenido", String.class));
  }
}
