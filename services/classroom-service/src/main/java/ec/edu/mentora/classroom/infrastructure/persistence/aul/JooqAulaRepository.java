package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import static ec.edu.mentora.classroom.infrastructure.persistence.jooq.Tables.AULA;

import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.classroom.infrastructure.persistence.jooq.tables.records.AulaRecord;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

/**
 * jOOQ adapter of the classroom repository.
 *
 * <p>Every transaction sets {@code app.tenant_id} before touching a table. The RLS policy of the
 * schema compares that value with {@code tenant_id}, so a query can never see another institution.
 *
 * <p>The class is not final on purpose: {@code @Repository} makes Spring wrap it in a CGLIB proxy
 * for exception translation, and CGLIB cannot subclass a final class.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Repository
public class JooqAulaRepository implements AulaRepository {

  private static final String CERRAR =
      "update aul.aula set estado = 'ARCHIVADA', actualizada_en = cast(? as timestamptz)"
          + " where id = ? and estado = 'ACTIVA'";

  private static final String IDS_VISIBLES =
      "select a.id from aul.aula a"
          + " where cast(? as boolean)"
          + "    or a.docente_id = ?"
          + "    or exists (select 1 from aul.miembro_aula m"
          + "               where m.tenant_id = a.tenant_id and m.aula_id = a.id"
          + "                 and m.usuario_id = ? and m.estado = 'ACTIVO')"
          + "    or exists (select 1 from aul.representante_estudiante r"
          + "               join aul.miembro_aula m"
          + "                 on m.tenant_id = r.tenant_id and m.usuario_id = r.estudiante_id"
          + "               where m.tenant_id = a.tenant_id and m.aula_id = a.id"
          + "                 and r.representante_id = ? and r.vigente"
          + "                 and m.estado = 'ACTIVO')"
          + " order by a.id";

  private final DSLContext dsl;

  public JooqAulaRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void save(Aula aula) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction
                .insertInto(AULA)
                .set(AULA.TENANT_ID, tenantId)
                .set(AULA.ID, aula.id())
                .set(AULA.ANIO_LECTIVO, (short) aula.anioLectivo())
                .set(AULA.PARALELO_ID, aula.paraleloId())
                .set(AULA.ASIGNATURA_ID, aula.asignaturaId())
                .set(AULA.DOCENTE_ID, aula.docenteId())
                .set(AULA.NOMBRE, aula.nombre())
                .set(AULA.CODIGO, aula.codigo())
                .set(AULA.ESTADO, aula.estado().name())
                .set(AULA.CREADA_EN, toOffsetDateTime(aula.creadaEn()))
                .set(AULA.ACTUALIZADA_EN, toOffsetDateTime(aula.actualizadaEn()))
                .execute());
  }

  @Override
  public Optional<Aula> findById(UUID id) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(AULA)
                .where(AULA.ID.eq(id))
                .fetchOptional(JooqAulaRepository::toDomain));
  }

  @Override
  public Optional<Aula> findByIdForUpdate(UUID id) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(AULA)
                .where(AULA.ID.eq(id))
                .forUpdate()
                .fetchOptional(JooqAulaRepository::toDomain));
  }

  @Override
  public Optional<Aula> findByNaturalKey(int anioLectivo, UUID paraleloId, UUID asignaturaId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(AULA)
                .where(AULA.ANIO_LECTIVO.eq((short) anioLectivo))
                .and(AULA.PARALELO_ID.eq(paraleloId))
                .and(AULA.ASIGNATURA_ID.eq(asignaturaId))
                .fetchOptional(JooqAulaRepository::toDomain));
  }

  @Override
  public boolean cerrar(UUID id, Instant momento) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl, tenantId, transaction -> transaction.execute(CERRAR, AulSql.hora(momento), id) > 0);
  }

  @Override
  public List<Aula> listar(@Nullable Integer anioLectivo, @Nullable UUID docenteId) {
    UUID tenantId = TenantContext.require();
    List<Condition> filtros = new ArrayList<>();
    if (anioLectivo != null) {
      filtros.add(AULA.ANIO_LECTIVO.eq((short) (int) anioLectivo));
    }
    if (docenteId != null) {
      filtros.add(AULA.DOCENTE_ID.eq(docenteId));
    }
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(AULA)
                .where(filtros)
                .orderBy(AULA.ANIO_LECTIVO.desc(), AULA.NOMBRE, AULA.ID)
                .fetch(JooqAulaRepository::toDomain));
  }

  @Override
  public List<UUID> listarIdsVisibles(UUID actorId, boolean administrador) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .fetch(IDS_VISIBLES, administrador, actorId, actorId, actorId)
                .map(record -> record.get("id", UUID.class)));
  }

  private static Aula toDomain(AulaRecord record) {
    return new Aula(
        record.getId(),
        record.getAnioLectivo(),
        record.getParaleloId(),
        record.getAsignaturaId(),
        record.getDocenteId(),
        record.getNombre(),
        record.getCodigo(),
        EstadoAula.fromDatabase(record.getEstado()),
        record.getCreadaEn().toInstant(),
        record.getActualizadaEn().toInstant());
  }

  private static OffsetDateTime toOffsetDateTime(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
