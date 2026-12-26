package ec.edu.mentora.content.infrastructure.persistence;

import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the {@code cnt.contenido} aggregate. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Repository
public class ContenidoJooqRepository implements ContenidoRepository {

  private static final String COLUMNAS =
      "tenant_id, id, aula_id, unidad_id, titulo, descripcion, tipo, contenido_texto, url,"
          + " archivo_id, estado, version, ultima_version, autor_id, creado_en, actualizado_en";

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public ContenidoJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void crear(Contenido contenido) {
    UUID tenantId = TenantContext.require();
    exigirTenant(contenido.tenantId(), tenantId);
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "insert into cnt.contenido ("
                + COLUMNAS
                + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,"
                + " cast(? as timestamptz), cast(? as timestamptz))",
            contenido.tenantId(),
            contenido.id(),
            contenido.aulaId(),
            contenido.unidadId(),
            contenido.titulo(),
            contenido.descripcion(),
            contenido.tipo().name(),
            contenido.contenidoTexto(),
            contenido.url(),
            contenido.archivoId(),
            contenido.estado().name(),
            contenido.version(),
            contenido.ultimaVersion(),
            contenido.autorId(),
            TenantSql.hora(contenido.creadoEn()),
            TenantSql.hora(contenido.actualizadoEn()));
  }

  @Override
  public boolean actualizar(Contenido contenido, long versionEsperada) {
    UUID tenantId = TenantContext.require();
    exigirTenant(contenido.tenantId(), tenantId);
    int filas =
        TenantSql.enTenant(dsl, tenantId)
            .execute(
                "update cnt.contenido set titulo = ?, descripcion = ?, contenido_texto = ?,"
                    + " url = ?, archivo_id = ?, estado = ?, version = ?, ultima_version = ?,"
                    + " actualizado_en = cast(? as timestamptz)"
                    + " where tenant_id = ? and id = ? and version = ?",
                contenido.titulo(),
                contenido.descripcion(),
                contenido.contenidoTexto(),
                contenido.url(),
                contenido.archivoId(),
                contenido.estado().name(),
                contenido.version(),
                contenido.ultimaVersion(),
                TenantSql.hora(contenido.actualizadoEn()),
                tenantId,
                contenido.id(),
                versionEsperada);
    return filas == 1;
  }

  @Override
  public Optional<Contenido> buscar(UUID contenidoId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select " + COLUMNAS + " from cnt.contenido where tenant_id = ? and id = ?",
                tenantId,
                contenidoId);
    return Optional.ofNullable(fila).map(ContenidoJooqRepository::mapear);
  }

  @Override
  public Optional<Contenido> buscarParaActualizar(UUID contenidoId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select "
                    + COLUMNAS
                    + " from cnt.contenido where tenant_id = ? and id = ? for update",
                tenantId,
                contenidoId);
    return Optional.ofNullable(fila).map(ContenidoJooqRepository::mapear);
  }

  @Override
  public List<Contenido> buscarPorArchivo(UUID archivoId) {
    UUID tenantId = TenantContext.require();
    return TenantSql.enTenant(dsl, tenantId)
        .fetch(
            "select "
                + COLUMNAS
                + " from cnt.contenido where tenant_id = ? and archivo_id = ?"
                + " order by creado_en, id",
            tenantId,
            archivoId)
        .map(ContenidoJooqRepository::mapear);
  }

  @Override
  public List<Contenido> listar(
      @Nullable UUID aulaId,
      @Nullable UUID unidadId,
      @Nullable EstadoContenido estado,
      @Nullable TipoContenido tipo) {
    UUID tenantId = TenantContext.require();
    return TenantSql.enTenant(dsl, tenantId)
        .fetch(
            "select "
                + COLUMNAS
                + " from cnt.contenido where tenant_id = ?"
                + " and (cast(? as uuid) is null or aula_id = cast(? as uuid))"
                + " and (cast(? as uuid) is null or unidad_id = cast(? as uuid))"
                + " and (cast(? as varchar) is null or estado = cast(? as varchar))"
                + " and (cast(? as varchar) is null or tipo = cast(? as varchar))"
                + " order by creado_en, id",
            tenantId,
            texto(aulaId),
            texto(aulaId),
            texto(unidadId),
            texto(unidadId),
            estado == null ? null : estado.name(),
            estado == null ? null : estado.name(),
            tipo == null ? null : tipo.name(),
            tipo == null ? null : tipo.name())
        .map(ContenidoJooqRepository::mapear);
  }

  private static @Nullable String texto(@Nullable UUID valor) {
    return valor == null ? null : valor.toString();
  }

  private static void exigirTenant(UUID esperado, UUID actual) {
    if (!esperado.equals(actual)) {
      throw new IllegalArgumentException("The content does not belong to the request tenant");
    }
  }

  private static Contenido mapear(Record fila) {
    return new Contenido(
        fila.get("id", UUID.class),
        fila.get("tenant_id", UUID.class),
        fila.get("aula_id", UUID.class),
        fila.get("unidad_id", UUID.class),
        fila.get("titulo", String.class),
        fila.get("descripcion", String.class),
        TipoContenido.valueOf(fila.get("tipo", String.class)),
        fila.get("contenido_texto", String.class),
        fila.get("url", String.class),
        fila.get("archivo_id", UUID.class),
        EstadoContenido.valueOf(fila.get("estado", String.class)),
        fila.get("version", Long.class),
        fila.get("ultima_version", Integer.class),
        fila.get("autor_id", UUID.class),
        instante(fila.get("creado_en", OffsetDateTime.class)),
        instante(fila.get("actualizado_en", OffsetDateTime.class)));
  }

  private static Instant instante(OffsetDateTime valor) {
    if (valor == null) {
      throw new IllegalStateException("A required timestamp column is null");
    }
    return valor.toInstant();
  }
}
