package ec.edu.mentora.content.infrastructure.persistence;

import ec.edu.mentora.content.application.port.out.SagaArchivoRepository;
import ec.edu.mentora.content.domain.EstadoSagaArchivo;
import ec.edu.mentora.content.domain.SagaArchivo;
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
import org.springframework.stereotype.Repository;

/** jOOQ adapter of {@code cnt.saga_archivo}; it never stores a bucket, key or file bytes. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Repository
public class SagaArchivoJooqRepository implements SagaArchivoRepository {

  private static final String COLUMNAS =
      "tenant_id, id, contenido_id, archivo_id, estado, version, hash_sha256, tipo_mime,"
          + " tamano_bytes, intentos_analisis, creada_en, enlace_expira_en, enlace_usado_en,"
          + " analisis_solicitado_en, plazo_veredicto_en, resuelta_en, motivo_cierre, actualizado_en";
  private static final String ABIERTAS =
      "select "
          + COLUMNAS
          + " from cnt.saga_archivo"
          + " where tenant_id = ? and estado in ('ENLACE_EMITIDO', 'EN_ANALISIS')"
          + " order by creada_en, id";
  private static final String UPSERT =
      "insert into cnt.saga_archivo ("
          + COLUMNAS
          + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as timestamptz),"
          + " cast(? as timestamptz), cast(? as timestamptz), cast(? as timestamptz),"
          + " cast(? as timestamptz), cast(? as timestamptz), ?, cast(? as timestamptz))"
          + " on conflict (tenant_id, id) do update set"
          + " estado = excluded.estado, version = excluded.version,"
          + " hash_sha256 = excluded.hash_sha256, tipo_mime = excluded.tipo_mime,"
          + " tamano_bytes = excluded.tamano_bytes,"
          + " intentos_analisis = excluded.intentos_analisis,"
          + " enlace_expira_en = excluded.enlace_expira_en,"
          + " enlace_usado_en = excluded.enlace_usado_en,"
          + " analisis_solicitado_en = excluded.analisis_solicitado_en,"
          + " plazo_veredicto_en = excluded.plazo_veredicto_en,"
          + " resuelta_en = excluded.resuelta_en, motivo_cierre = excluded.motivo_cierre,"
          + " actualizado_en = excluded.actualizado_en"
          + " where cnt.saga_archivo.version < excluded.version";
  private static final String REGISTRAR_TENANT =
      "insert into cnt.saga_archivo_tenant (tenant_id) values (?) on conflict do nothing";

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public SagaArchivoJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<SagaArchivo> buscar(UUID sagaId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select " + COLUMNAS + " from cnt.saga_archivo where tenant_id = ? and id = ?",
                tenantId,
                sagaId);
    return Optional.ofNullable(fila).map(SagaArchivoJooqRepository::mapear);
  }

  @Override
  public Optional<SagaArchivo> buscarPorArchivo(UUID archivoId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select "
                    + COLUMNAS
                    + " from cnt.saga_archivo where tenant_id = ? and archivo_id = ?"
                    + " order by creada_en desc, id desc limit 1",
                tenantId,
                archivoId);
    return Optional.ofNullable(fila).map(SagaArchivoJooqRepository::mapear);
  }

  @Override
  public List<SagaArchivo> listarAbiertas() {
    UUID tenantId = TenantContext.require();
    return TenantSql.enTenant(dsl, tenantId)
        .fetch(ABIERTAS, tenantId)
        .map(SagaArchivoJooqRepository::mapear);
  }

  @Override
  public List<UUID> tenants() {
    return dsl.fetch("select tenant_id from cnt.saga_archivo_tenant order by tenant_id")
        .map(fila -> fila.get("tenant_id", UUID.class));
  }

  @Override
  public void guardar(SagaArchivo saga) {
    UUID tenantId = TenantContext.require();
    if (!saga.tenantId().equals(tenantId)) {
      throw new IllegalArgumentException("The upload saga does not belong to the request tenant");
    }
    TenantSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          transaction.execute(
              UPSERT,
              saga.tenantId(),
              saga.id(),
              saga.contenidoId(),
              saga.archivoId(),
              saga.estado().name(),
              saga.version(),
              saga.hashSha256(),
              saga.tipoMime(),
              saga.tamanoBytes(),
              saga.intentosAnalisis(),
              TenantSql.hora(saga.creadaEn()),
              TenantSql.hora(saga.enlaceExpiraEn()),
              saga.enlaceUsadoEn() == null ? null : TenantSql.hora(saga.enlaceUsadoEn()),
              saga.analisisSolicitadoEn() == null
                  ? null
                  : TenantSql.hora(saga.analisisSolicitadoEn()),
              TenantSql.hora(saga.plazoVeredictoEn()),
              saga.resueltaEn() == null ? null : TenantSql.hora(saga.resueltaEn()),
              saga.motivoCierre(),
              TenantSql.hora(saga.actualizadoEn()));
          transaction.execute(REGISTRAR_TENANT, tenantId);
          return null;
        });
  }

  private static SagaArchivo mapear(Record fila) {
    return new SagaArchivo(
        fila.get("id", UUID.class),
        fila.get("tenant_id", UUID.class),
        fila.get("contenido_id", UUID.class),
        fila.get("archivo_id", UUID.class),
        EstadoSagaArchivo.valueOf(fila.get("estado", String.class)),
        fila.get("version", Long.class),
        fila.get("hash_sha256", String.class),
        fila.get("tipo_mime", String.class),
        fila.get("tamano_bytes", Long.class),
        fila.get("intentos_analisis", Integer.class),
        instanteRequerido(fila.get("creada_en", OffsetDateTime.class)),
        instanteRequerido(fila.get("enlace_expira_en", OffsetDateTime.class)),
        instanteOpcional(fila.get("enlace_usado_en", OffsetDateTime.class)),
        instanteOpcional(fila.get("analisis_solicitado_en", OffsetDateTime.class)),
        instanteRequerido(fila.get("plazo_veredicto_en", OffsetDateTime.class)),
        instanteOpcional(fila.get("resuelta_en", OffsetDateTime.class)),
        fila.get("motivo_cierre", String.class),
        instanteRequerido(fila.get("actualizado_en", OffsetDateTime.class)));
  }

  private static Instant instanteRequerido(OffsetDateTime valor) {
    if (valor == null) {
      throw new IllegalStateException("A required upload saga timestamp is missing");
    }
    return valor.toInstant();
  }

  private static Instant instanteOpcional(OffsetDateTime valor) {
    return valor == null ? null : valor.toInstant();
  }
}
