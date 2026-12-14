package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import static ec.edu.mentora.classroom.infrastructure.persistence.jooq.Tables.ACTIVIDAD_CALENDARIO;

import ec.edu.mentora.classroom.application.port.out.CalendarioRepository;
import ec.edu.mentora.classroom.domain.ActividadCalendario;
import ec.edu.mentora.classroom.domain.TipoActividadCalendario;
import ec.edu.mentora.classroom.infrastructure.persistence.jooq.tables.records.ActividadCalendarioRecord;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the calendar of the classrooms. */
@Repository
public class JooqCalendarioRepository implements CalendarioRepository {

  private final DSLContext dsl;

  public JooqCalendarioRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void save(ActividadCalendario actividad) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction
                .insertInto(ACTIVIDAD_CALENDARIO)
                .set(ACTIVIDAD_CALENDARIO.TENANT_ID, tenantId)
                .set(ACTIVIDAD_CALENDARIO.ID, actividad.id())
                .set(ACTIVIDAD_CALENDARIO.AULA_ID, actividad.aulaId())
                .set(ACTIVIDAD_CALENDARIO.TITULO, actividad.titulo())
                .set(ACTIVIDAD_CALENDARIO.DESCRIPCION, actividad.descripcion())
                .set(ACTIVIDAD_CALENDARIO.TIPO, actividad.tipo().name())
                .set(ACTIVIDAD_CALENDARIO.INICIO_EN, hora(actividad.inicioEn()))
                .set(ACTIVIDAD_CALENDARIO.FIN_EN, hora(actividad.finEn()))
                .set(ACTIVIDAD_CALENDARIO.TODO_EL_DIA, actividad.todoElDia())
                .set(ACTIVIDAD_CALENDARIO.CREADA_POR, actividad.creadaPor())
                .set(ACTIVIDAD_CALENDARIO.CREADA_EN, hora(actividad.creadaEn()))
                .execute());
  }

  @Override
  public Optional<ActividadCalendario> find(UUID aulaId, UUID actividadId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(ACTIVIDAD_CALENDARIO)
                .where(ACTIVIDAD_CALENDARIO.AULA_ID.eq(aulaId))
                .and(ACTIVIDAD_CALENDARIO.ID.eq(actividadId))
                .fetchOptional(JooqCalendarioRepository::toDomain));
  }

  @Override
  public List<ActividadCalendario> listarPorAula(
      UUID aulaId, @Nullable Instant desde, @Nullable Instant hasta) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(ACTIVIDAD_CALENDARIO)
                .where(ACTIVIDAD_CALENDARIO.AULA_ID.eq(aulaId))
                .and(ventana(desde, hasta))
                .orderBy(ACTIVIDAD_CALENDARIO.INICIO_EN, ACTIVIDAD_CALENDARIO.ID)
                .fetch(JooqCalendarioRepository::toDomain));
  }

  @Override
  public List<ActividadCalendario> listarPorAulas(
      Collection<UUID> aulaIds, @Nullable Instant desde, @Nullable Instant hasta) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(ACTIVIDAD_CALENDARIO)
                .where(ACTIVIDAD_CALENDARIO.AULA_ID.in(aulaIds))
                .and(ventana(desde, hasta))
                .orderBy(ACTIVIDAD_CALENDARIO.INICIO_EN, ACTIVIDAD_CALENDARIO.ID)
                .fetch(JooqCalendarioRepository::toDomain));
  }

  private static Condition ventana(@Nullable Instant desde, @Nullable Instant hasta) {
    List<Condition> filtros = new ArrayList<>();
    if (desde != null) {
      filtros.add(ACTIVIDAD_CALENDARIO.INICIO_EN.ge(hora(desde)));
    }
    if (hasta != null) {
      filtros.add(ACTIVIDAD_CALENDARIO.INICIO_EN.le(hora(hasta)));
    }
    return org.jooq.impl.DSL.and(filtros);
  }

  private static ActividadCalendario toDomain(ActividadCalendarioRecord record) {
    return new ActividadCalendario(
        record.getId(),
        record.getAulaId(),
        record.getTitulo(),
        record.getDescripcion(),
        TipoActividadCalendario.fromDatabase(record.getTipo()),
        record.getInicioEn().toInstant(),
        record.getFinEn().toInstant(),
        record.getTodoElDia(),
        record.getCreadaPor(),
        record.getCreadaEn().toInstant());
  }

  private static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}
