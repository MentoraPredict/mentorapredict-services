package ec.edu.mentora.assignment.infrastructure.persistence;

import ec.edu.mentora.assignment.application.port.out.TareaRepository;
import ec.edu.mentora.assignment.domain.CriterioRubrica;
import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Rubrica;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.assignment.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the {@code asg.tarea} aggregate and its optional rubric. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Repository
public class TareaJooqRepository implements TareaRepository {

  private static final String COLUMNAS =
      "tenant_id, id, aula_id, unidad_id, titulo, descripcion, puntaje_maximo, vence_en,"
          + " permite_entrega_tardia, estado, publicada_en, publicada_por, creada_por, version,"
          + " creada_en, actualizada_en";
  private static final String ACTUALIZAR =
      "update asg.tarea set titulo = ?, descripcion = ?, puntaje_maximo = ?,"
          + " vence_en = cast(? as timestamptz), permite_entrega_tardia = ?,"
          + " estado = ?, publicada_en = cast(? as timestamptz), publicada_por = ?,"
          + " version = ?, actualizada_en = cast(? as timestamptz)"
          + " where tenant_id = ? and id = ? and version = ?";

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public TareaJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void crear(Tarea tarea) {
    UUID tenantId = TenantContext.require();
    exigirTenant(tarea.tenantId(), tenantId);
    TenantSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          transaction.execute(
              "insert into asg.tarea ("
                  + COLUMNAS
                  + ") values (?, ?, ?, ?, ?, ?, ?, cast(? as timestamptz), ?, ?,"
                  + " cast(? as timestamptz), ?, ?, ?, cast(? as timestamptz),"
                  + " cast(? as timestamptz))",
              tarea.tenantId(),
              tarea.id(),
              tarea.aulaId(),
              tarea.unidadId(),
              tarea.titulo(),
              tarea.descripcion(),
              tarea.puntajeMaximo(),
              TenantSql.hora(tarea.venceEn()),
              tarea.permiteEntregaTardia(),
              tarea.estado().name(),
              tarea.publicadaEn() == null ? null : TenantSql.hora(tarea.publicadaEn()),
              tarea.publicadaPor(),
              tarea.creadaPor(),
              tarea.version(),
              TenantSql.hora(tarea.creadaEn()),
              TenantSql.hora(tarea.actualizadaEn()));
          if (tarea.rubrica() != null) {
            insertarRubrica(transaction, tarea.tenantId(), tarea.id(), tarea.rubrica());
          }
          return null;
        });
  }

  @Override
  public boolean actualizar(Tarea tarea, long versionEsperada, boolean reemplazarRubrica) {
    UUID tenantId = TenantContext.require();
    exigirTenant(tarea.tenantId(), tenantId);
    return TenantSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          int filas =
              transaction.execute(
                  ACTUALIZAR,
                  tarea.titulo(),
                  tarea.descripcion(),
                  tarea.puntajeMaximo(),
                  TenantSql.hora(tarea.venceEn()),
                  tarea.permiteEntregaTardia(),
                  tarea.estado().name(),
                  tarea.publicadaEn() == null ? null : TenantSql.hora(tarea.publicadaEn()),
                  tarea.publicadaPor(),
                  tarea.version(),
                  TenantSql.hora(tarea.actualizadaEn()),
                  tenantId,
                  tarea.id(),
                  versionEsperada);
          if (filas != 1) {
            return false;
          }
          if (reemplazarRubrica) {
            transaction.execute(
                "delete from asg.rubrica where tenant_id = ? and tarea_id = ?",
                tenantId,
                tarea.id());
            if (tarea.rubrica() != null) {
              insertarRubrica(transaction, tenantId, tarea.id(), tarea.rubrica());
            }
          }
          return true;
        });
  }

  @Override
  public Optional<Tarea> buscar(UUID tareaId) {
    return buscar(tareaId, false);
  }

  @Override
  public Optional<Tarea> buscarParaActualizar(UUID tareaId) {
    return buscar(tareaId, true);
  }

  private Optional<Tarea> buscar(UUID tareaId, boolean bloquear) {
    UUID tenantId = TenantContext.require();
    DSLContext contexto = TenantSql.enTenant(dsl, tenantId);
    Record fila =
        contexto.fetchOne(
            "select "
                + COLUMNAS
                + " from asg.tarea where tenant_id = ? and id = ?"
                + (bloquear ? " for update" : ""),
            tenantId,
            tareaId);
    if (fila == null) {
      return Optional.empty();
    }
    return Optional.of(mapear(fila, cargarRubrica(contexto, tenantId, tareaId)));
  }

  @Override
  public List<Tarea> listar(UUID aulaId, @Nullable UUID unidadId, @Nullable EstadoTarea estado) {
    UUID tenantId = TenantContext.require();
    DSLContext contexto = TenantSql.enTenant(dsl, tenantId);
    return contexto
        .fetch(
            "select "
                + COLUMNAS
                + " from asg.tarea where tenant_id = ? and aula_id = ?"
                + " and (cast(? as uuid) is null or unidad_id = cast(? as uuid))"
                + " and (cast(? as varchar) is null or estado = cast(? as varchar))"
                + " order by creada_en, id",
            tenantId,
            aulaId,
            texto(unidadId),
            texto(unidadId),
            estado == null ? null : estado.name(),
            estado == null ? null : estado.name())
        .map(fila -> mapear(fila, cargarRubrica(contexto, tenantId, fila.get("id", UUID.class))));
  }

  private static void insertarRubrica(
      DSLContext transaction, UUID tenantId, UUID tareaId, Rubrica rubrica) {
    transaction.execute(
        "insert into asg.rubrica (tenant_id, id, tarea_id) values (?, ?, ?)",
        tenantId,
        rubrica.id(),
        tareaId);
    int orden = 1;
    for (CriterioRubrica criterio : rubrica.criterios()) {
      transaction.execute(
          "insert into asg.criterio_rubrica"
              + " (tenant_id, id, rubrica_id, orden, descripcion, porcentaje)"
              + " values (?, ?, ?, ?, ?, ?)",
          tenantId,
          criterio.id(),
          rubrica.id(),
          orden++,
          criterio.descripcion(),
          criterio.porcentajeNormalizado());
    }
  }

  private static @Nullable Rubrica cargarRubrica(DSLContext contexto, UUID tenantId, UUID tareaId) {
    Record fila =
        contexto.fetchOne(
            "select id from asg.rubrica where tenant_id = ? and tarea_id = ?", tenantId, tareaId);
    if (fila == null) {
      return null;
    }
    UUID rubricaId = fila.get("id", UUID.class);
    List<CriterioRubrica> criterios =
        contexto
            .fetch(
                "select id, descripcion, porcentaje from asg.criterio_rubrica"
                    + " where tenant_id = ? and rubrica_id = ? order by orden",
                tenantId,
                rubricaId)
            .map(
                criterio ->
                    new CriterioRubrica(
                        criterio.get("id", UUID.class),
                        criterio.get("descripcion", String.class),
                        criterio.get("porcentaje", BigDecimal.class)));
    return new Rubrica(rubricaId, criterios);
  }

  private static @Nullable String texto(@Nullable UUID valor) {
    return valor == null ? null : valor.toString();
  }

  private static void exigirTenant(UUID esperado, UUID actual) {
    if (!esperado.equals(actual)) {
      throw new IllegalArgumentException("The assignment does not belong to the request tenant");
    }
  }

  private static Tarea mapear(Record fila, @Nullable Rubrica rubrica) {
    BigDecimal puntaje = fila.get("puntaje_maximo", BigDecimal.class);
    if (puntaje == null) {
      throw new IllegalStateException("The assignment score is required");
    }
    return new Tarea(
        fila.get("id", UUID.class),
        fila.get("tenant_id", UUID.class),
        fila.get("aula_id", UUID.class),
        fila.get("unidad_id", UUID.class),
        fila.get("titulo", String.class),
        fila.get("descripcion", String.class),
        puntaje,
        instante(fila.get("vence_en", OffsetDateTime.class)),
        Boolean.TRUE.equals(fila.get("permite_entrega_tardia", Boolean.class)),
        EstadoTarea.valueOf(fila.get("estado", String.class)),
        instanteOpcional(fila.get("publicada_en", OffsetDateTime.class)),
        fila.get("publicada_por", UUID.class),
        fila.get("creada_por", UUID.class),
        rubrica,
        fila.get("version", Long.class),
        instante(fila.get("creada_en", OffsetDateTime.class)),
        instante(fila.get("actualizada_en", OffsetDateTime.class)));
  }

  private static Instant instante(@Nullable OffsetDateTime valor) {
    if (valor == null) {
      throw new IllegalStateException("A required timestamp column is null");
    }
    return valor.toInstant();
  }

  private static @Nullable Instant instanteOpcional(@Nullable OffsetDateTime valor) {
    return valor == null ? null : valor.toInstant();
  }
}
