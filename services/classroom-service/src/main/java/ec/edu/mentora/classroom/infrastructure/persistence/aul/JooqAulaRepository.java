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
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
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
@Repository
public class JooqAulaRepository implements AulaRepository {

  private final DSLContext dsl;

  public JooqAulaRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void save(Aula aula) {
    UUID tenantId = TenantContext.require();
    dsl.transaction(
        configuration -> {
          DSLContext transaction = DSL.using(configuration);
          setTenant(transaction, tenantId);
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
              .execute();
        });
  }

  @Override
  public Optional<Aula> findById(UUID id) {
    UUID tenantId = TenantContext.require();
    return dsl.transactionResult(
        configuration -> {
          DSLContext transaction = DSL.using(configuration);
          setTenant(transaction, tenantId);
          return transaction
              .selectFrom(AULA)
              .where(AULA.ID.eq(id))
              .fetchOptional(JooqAulaRepository::toDomain);
        });
  }

  private static void setTenant(DSLContext transaction, UUID tenantId) {
    transaction.execute("select set_config('app.tenant_id', ?, true)", tenantId.toString());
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
