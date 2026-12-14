package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import static ec.edu.mentora.classroom.infrastructure.persistence.jooq.Tables.ANUNCIO;

import ec.edu.mentora.classroom.application.port.out.AnuncioRepository;
import ec.edu.mentora.classroom.domain.Anuncio;
import ec.edu.mentora.classroom.infrastructure.persistence.jooq.tables.records.AnuncioRecord;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the announcements of a classroom. */
@Repository
public class JooqAnuncioRepository implements AnuncioRepository {

  private final DSLContext dsl;

  public JooqAnuncioRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void save(Anuncio anuncio) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction
                .insertInto(ANUNCIO)
                .set(ANUNCIO.TENANT_ID, tenantId)
                .set(ANUNCIO.ID, anuncio.id())
                .set(ANUNCIO.AULA_ID, anuncio.aulaId())
                .set(ANUNCIO.AUTOR_ID, anuncio.autorId())
                .set(ANUNCIO.TITULO, anuncio.titulo())
                .set(ANUNCIO.CONTENIDO, anuncio.contenido())
                .set(ANUNCIO.FIJADO, anuncio.fijado())
                .set(ANUNCIO.PUBLICADO_EN, hora(anuncio.publicadoEn()))
                .set(ANUNCIO.ACTUALIZADO_EN, hora(anuncio.actualizadoEn()))
                .execute());
  }

  @Override
  public Optional<Anuncio> find(UUID aulaId, UUID anuncioId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(ANUNCIO)
                .where(ANUNCIO.AULA_ID.eq(aulaId))
                .and(ANUNCIO.ID.eq(anuncioId))
                .fetchOptional(JooqAnuncioRepository::toDomain));
  }

  @Override
  public List<Anuncio> listar(UUID aulaId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .selectFrom(ANUNCIO)
                .where(ANUNCIO.AULA_ID.eq(aulaId))
                .orderBy(ANUNCIO.FIJADO.desc(), ANUNCIO.PUBLICADO_EN.desc(), ANUNCIO.ID)
                .fetch(JooqAnuncioRepository::toDomain));
  }

  private static Anuncio toDomain(AnuncioRecord record) {
    return new Anuncio(
        record.getId(),
        record.getAulaId(),
        record.getAutorId(),
        record.getTitulo(),
        record.getContenido(),
        record.getFijado(),
        record.getPublicadoEn().toInstant(),
        record.getActualizadoEn().toInstant());
  }

  private static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}
