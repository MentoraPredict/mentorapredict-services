package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.ActividadHoraRepository;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

/**
 * jOOQ adapter of the hourly activity aggregate.
 *
 * <p>The table is new (V4), so the adapter uses plain jOOQ SQL instead of regenerating the whole
 * {@code src/jooq/java} tree. The registration is an upsert that adds the deltas to the counters of
 * the hour; the batch marks closed buckets as published.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Repository
public class JooqActividadHoraRepository implements ActividadHoraRepository {

  private static final Table<Record> TABLA = DSL.table("aul.actividad_hora");
  private static final Field<UUID> AULA_ID = DSL.field("aula_id", UUID.class);
  private static final Field<OffsetDateTime> HORA = DSL.field("hora", OffsetDateTime.class);
  private static final Field<Integer> ACCESOS = DSL.field("accesos", Integer.class);
  private static final Field<Integer> ENTREGAS_A_TIEMPO =
      DSL.field("entregas_a_tiempo", Integer.class);
  private static final Field<Integer> ENTREGAS_TARDIAS =
      DSL.field("entregas_tardias", Integer.class);
  private static final Field<Integer> PARTICIPACIONES = DSL.field("participaciones", Integer.class);
  private static final Field<Integer> MINUTOS_ACTIVIDAD =
      DSL.field("minutos_actividad", Integer.class);
  private static final Field<OffsetDateTime> ACTUALIZADA_EN =
      DSL.field("actualizada_en", OffsetDateTime.class);
  private static final Field<OffsetDateTime> PUBLICADO_EN =
      DSL.field("publicado_en", OffsetDateTime.class);

  private static final String REGISTRAR =
      "insert into aul.actividad_hora"
          + " (tenant_id, aula_id, hora, accesos, entregas_a_tiempo, entregas_tardias,"
          + "  participaciones, minutos_actividad, actualizada_en)"
          + " values (?, ?, cast(? as timestamptz), ?, ?, ?, ?, ?, cast(? as timestamptz))"
          + " on conflict (tenant_id, aula_id, hora) do update set"
          + "   accesos = aul.actividad_hora.accesos + excluded.accesos,"
          + "   entregas_a_tiempo = aul.actividad_hora.entregas_a_tiempo + excluded.entregas_a_tiempo,"
          + "   entregas_tardias = aul.actividad_hora.entregas_tardias + excluded.entregas_tardias,"
          + "   participaciones = aul.actividad_hora.participaciones + excluded.participaciones,"
          + "   minutos_actividad = aul.actividad_hora.minutos_actividad + excluded.minutos_actividad,"
          + "   actualizada_en = excluded.actualizada_en"
          + " returning aula_id, hora, accesos, entregas_a_tiempo, entregas_tardias,"
          + "           participaciones, minutos_actividad, actualizada_en, publicado_en";

  private static final String REGISTRAR_TENANT =
      "insert into aul.actividad_tenant (tenant_id) values (?) on conflict do nothing";

  private static final String TENANTS =
      "select tenant_id from aul.actividad_tenant order by tenant_id";

  private static final String MARCAR_PUBLICADA =
      "update aul.actividad_hora set publicado_en = now()"
          + " where aula_id = ? and hora = cast(? as timestamptz) and publicado_en is null";

  private final DSLContext dsl;

  public JooqActividadHoraRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public ActividadHora registrar(
      UUID aulaId, Instant hora, ContadoresActividad delta, Instant ahora) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          Record record =
              transaction.fetchOne(
                  REGISTRAR,
                  tenantId,
                  aulaId,
                  hora(hora),
                  delta.accesos(),
                  delta.entregasATiempo(),
                  delta.entregasTardias(),
                  delta.participaciones(),
                  delta.minutosActividad(),
                  hora(ahora));
          transaction.execute(REGISTRAR_TENANT, tenantId);
          return toDomain(Objects.requireNonNull(record, "activity bucket"));
        });
  }

  @Override
  public List<ActividadHora> listar(UUID aulaId, @Nullable Instant desde, @Nullable Instant hasta) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          List<Condition> filtros = new ArrayList<>();
          filtros.add(AULA_ID.eq(aulaId));
          if (desde != null) {
            filtros.add(HORA.ge(hora(desde)));
          }
          if (hasta != null) {
            filtros.add(HORA.le(hora(hasta)));
          }
          return transaction
              .select(
                  AULA_ID,
                  HORA,
                  ACCESOS,
                  ENTREGAS_A_TIEMPO,
                  ENTREGAS_TARDIAS,
                  PARTICIPACIONES,
                  MINUTOS_ACTIVIDAD,
                  ACTUALIZADA_EN,
                  PUBLICADO_EN)
              .from(TABLA)
              .where(filtros)
              .orderBy(HORA)
              .fetch(JooqActividadHoraRepository::toDomain);
        });
  }

  @Override
  public List<UUID> tenantsConActividad() {
    return dsl.fetch(TENANTS).map(record -> record.get("tenant_id", UUID.class));
  }

  @Override
  public List<ActividadHora> pendientes(Instant antesDe) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .select(
                    AULA_ID,
                    HORA,
                    ACCESOS,
                    ENTREGAS_A_TIEMPO,
                    ENTREGAS_TARDIAS,
                    PARTICIPACIONES,
                    MINUTOS_ACTIVIDAD,
                    ACTUALIZADA_EN,
                    PUBLICADO_EN)
                .from(TABLA)
                .where(PUBLICADO_EN.isNull())
                .and(HORA.lt(hora(antesDe)))
                .orderBy(HORA, AULA_ID)
                .fetch(JooqActividadHoraRepository::toDomain));
  }

  @Override
  public void marcarPublicada(UUID aulaId, Instant hora) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl, tenantId, transaction -> transaction.execute(MARCAR_PUBLICADA, aulaId, hora(hora)));
  }

  private static ActividadHora toDomain(Record record) {
    ContadoresActividad contadores =
        new ContadoresActividad(
            record.get(ACCESOS),
            record.get(ENTREGAS_A_TIEMPO),
            record.get(ENTREGAS_TARDIAS),
            record.get(PARTICIPACIONES),
            record.get(MINUTOS_ACTIVIDAD));
    return new ActividadHora(
        record.get(AULA_ID),
        Objects.requireNonNull(record.get(HORA)).toInstant(),
        contadores,
        Objects.requireNonNull(record.get(ACTUALIZADA_EN)).toInstant(),
        record.get(PUBLICADO_EN) != null);
  }

  private static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}
