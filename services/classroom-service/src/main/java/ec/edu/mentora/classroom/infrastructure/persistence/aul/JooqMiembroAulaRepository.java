package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.domain.EstadoMiembro;
import ec.edu.mentora.classroom.domain.MiembroAula;
import ec.edu.mentora.classroom.domain.RolMiembro;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * jOOQ adapter of the members of a classroom.
 *
 * <p>The adapter uses plain SQL because the generated class predates {@code nombre_visible}; the
 * display name is the only personal data the classroom keeps and it never includes identification
 * or contact data.
 */
@Repository
public class JooqMiembroAulaRepository implements MiembroAulaRepository {

  private static final String COLUMNAS =
      "aula_id, usuario_id, rol, estado, nombre_visible, unido_en, retirado_en";

  private static final String BUSCAR =
      "select " + COLUMNAS + " from aul.miembro_aula where aula_id = ? and usuario_id = ?";

  private static final String ACTIVOS =
      "select "
          + COLUMNAS
          + " from aul.miembro_aula where aula_id = ? and estado = 'ACTIVO'"
          + " order by case rol when 'DOCENTE' then 0 else 1 end,"
          + "          lower(coalesce(nombre_visible, '')), usuario_id";

  private static final String MATRICULAR =
      "insert into aul.miembro_aula"
          + " (tenant_id, aula_id, usuario_id, rol, estado, unido_en, retirado_en, nombre_visible)"
          + " values (?, ?, ?, ?, 'ACTIVO', cast(? as timestamptz), null, ?)"
          + " on conflict (tenant_id, aula_id, usuario_id) do update"
          + " set rol = excluded.rol, estado = 'ACTIVO', retirado_en = null,"
          + "     unido_en = excluded.unido_en,"
          + "     nombre_visible = coalesce(excluded.nombre_visible,"
          + "                               aul.miembro_aula.nombre_visible)"
          + " where aul.miembro_aula.estado = 'RETIRADO'"
          + " returning aula_id";

  private static final String RETIRAR =
      "update aul.miembro_aula set estado = 'RETIRADO', retirado_en = cast(? as timestamptz)"
          + " where aula_id = ? and usuario_id = ? and estado = 'ACTIVO'";

  private static final String ES_ACTIVO =
      "select exists(select 1 from aul.miembro_aula"
          + " where aula_id = ? and usuario_id = ? and estado = 'ACTIVO')";

  private static final String ES_REPRESENTANTE =
      "select exists(select 1 from aul.representante_estudiante r"
          + " join aul.miembro_aula m on m.tenant_id = r.tenant_id"
          + "   and m.usuario_id = r.estudiante_id"
          + " where m.aula_id = ? and r.representante_id = ? and r.vigente"
          + "   and m.estado = 'ACTIVO')";

  private final DSLContext dsl;

  public JooqMiembroAulaRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<MiembroAula> find(UUID aulaId, UUID usuarioId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .fetchOptional(BUSCAR, aulaId, usuarioId)
                .map(JooqMiembroAulaRepository::toDomain));
  }

  @Override
  public List<MiembroAula> listarActivos(UUID aulaId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> transaction.fetch(ACTIVOS, aulaId).map(JooqMiembroAulaRepository::toDomain));
  }

  @Override
  public boolean matricular(MiembroAula miembro) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .fetchOptional(
                    MATRICULAR,
                    tenantId,
                    miembro.aulaId(),
                    miembro.usuarioId(),
                    miembro.rol().name(),
                    AulSql.hora(miembro.unidoEn()),
                    miembro.nombreVisible())
                .isPresent());
  }

  @Override
  public boolean retirar(UUID aulaId, UUID usuarioId, Instant momento) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> transaction.execute(RETIRAR, AulSql.hora(momento), aulaId, usuarioId) > 0);
  }

  @Override
  public boolean esMiembroActivo(UUID aulaId, UUID usuarioId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl, tenantId, transaction -> existe(transaction.fetchOne(ES_ACTIVO, aulaId, usuarioId)));
  }

  @Override
  public boolean esRepresentanteDeMiembro(UUID aulaId, UUID representanteId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> existe(transaction.fetchOne(ES_REPRESENTANTE, aulaId, representanteId)));
  }

  private static boolean existe(Record record) {
    return record != null && Boolean.TRUE.equals(record.get(0, Boolean.class));
  }

  private static MiembroAula toDomain(Record record) {
    OffsetDateTime retiradoEn = record.get("retirado_en", OffsetDateTime.class);
    return new MiembroAula(
        Objects.requireNonNull(record.get("aula_id", UUID.class)),
        Objects.requireNonNull(record.get("usuario_id", UUID.class)),
        RolMiembro.fromDatabase(record.get("rol", String.class)),
        EstadoMiembro.fromDatabase(record.get("estado", String.class)),
        record.get("nombre_visible", String.class),
        Objects.requireNonNull(record.get("unido_en", OffsetDateTime.class)).toInstant(),
        retiradoEn == null ? null : retiradoEn.toInstant());
  }
}
