package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import static ec.edu.mentora.classroom.infrastructure.persistence.jooq.Tables.UNIDAD;

import ec.edu.mentora.classroom.application.port.out.UnidadRepository;
import ec.edu.mentora.classroom.domain.Unidad;
import ec.edu.mentora.classroom.infrastructure.persistence.jooq.tables.records.UnidadRecord;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the units of a classroom. */
@Repository
public class JooqUnidadRepository implements UnidadRepository {

  private static final String SIGUIENTE_ORDEN =
      "select coalesce(max(orden), 0) + 1 as siguiente from aul.unidad where aula_id = ?";

  private final DSLContext dsl;

  public JooqUnidadRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void save(Unidad unidad) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction
                .insertInto(UNIDAD)
                .set(UNIDAD.TENANT_ID, tenantId)
                .set(UNIDAD.ID, unidad.id())
                .set(UNIDAD.AULA_ID, unidad.aulaId())
                .set(UNIDAD.TITULO, unidad.titulo())
                .set(UNIDAD.DESCRIPCION, unidad.descripcion())
                .set(UNIDAD.ORDEN, (short) unidad.orden())
                .set(UNIDAD.INICIA_EN, unidad.iniciaEn())
                .set(UNIDAD.TERMINA_EN, unidad.terminaEn())
                .set(UNIDAD.CREADA_EN, hora(unidad.creadaEn()))
                .execute());
  }

  @Override
  public Optional<Unidad> find(UUID aulaId, UUID unidadId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(UNIDAD)
                .where(UNIDAD.AULA_ID.eq(aulaId))
                .and(UNIDAD.ID.eq(unidadId))
                .fetchOptional(JooqUnidadRepository::toDomain));
  }

  @Override
  public List<Unidad> listar(UUID aulaId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(UNIDAD)
                .where(UNIDAD.AULA_ID.eq(aulaId))
                .orderBy(UNIDAD.ORDEN, UNIDAD.ID)
                .fetch(JooqUnidadRepository::toDomain));
  }

  @Override
  public int siguienteOrden(UUID aulaId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          Integer siguiente =
              transaction.fetchOne(SIGUIENTE_ORDEN, aulaId).get("siguiente", Integer.class);
          return siguiente == null ? Integer.valueOf(1) : siguiente;
        });
  }

  private static Unidad toDomain(UnidadRecord record) {
    return new Unidad(
        record.getId(),
        record.getAulaId(),
        record.getTitulo(),
        record.getDescripcion(),
        record.getOrden(),
        record.getIniciaEn(),
        record.getTerminaEn(),
        record.getCreadaEn().toInstant());
  }

  private static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}
