package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.ConflictoVersionException;
import ec.edu.mentora.attendance.application.port.out.ReglasInasistenciaPort;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the institution absence rules. */
@Repository
class ReglasInasistenciaJooqRepository implements ReglasInasistenciaPort {

  private final DSLContext sql;

  ReglasInasistenciaJooqRepository(DSLContext sql) {
    this.sql = sql;
  }

  @Override
  public Optional<ReglaInasistencia> buscar() {
    UUID tenantId = TenantContext.require();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select tenant_id, dias_correccion, dias_falta_consecutiva, umbral_preaviso,
                  umbral_critico, version, actualizada_en, actualizada_por
                from regla_inasistencia where tenant_id = ?
                """,
                tenantId);
    return row == null ? Optional.empty() : Optional.of(map(row));
  }

  @Override
  public ReglaInasistencia guardar(ReglaInasistencia regla, long versionEsperada) {
    UUID tenantId = TenantContext.require();
    if (!regla.tenantId().equals(tenantId)) {
      throw new IllegalArgumentException("The rules belong to another institution");
    }
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    Record updated =
        tx.fetchOne(
            """
            update regla_inasistencia
            set dias_correccion = ?, dias_falta_consecutiva = ?, umbral_preaviso = ?,
              umbral_critico = ?, version = version + 1, actualizada_en = cast(? as timestamptz),
              actualizada_por = ?
            where tenant_id = ? and version = ?
            returning tenant_id, dias_correccion, dias_falta_consecutiva, umbral_preaviso,
              umbral_critico, version, actualizada_en, actualizada_por
            """,
            regla.diasCorreccion(),
            regla.diasFaltaConsecutiva(),
            regla.umbralPreaviso(),
            regla.umbralCritico(),
            regla.actualizadaEn(),
            regla.actualizadaPor(),
            tenantId,
            versionEsperada);
    if (updated != null) {
      return map(updated);
    }
    if (buscar().isPresent()) {
      throw new ConflictoVersionException("The absence rules were changed by another request");
    }
    if (versionEsperada != 0L) {
      throw new ConflictoVersionException("The absence rules no longer exist");
    }
    return insertar(tx, tenantId, regla);
  }

  private ReglaInasistencia insertar(DSLContext tx, UUID tenantId, ReglaInasistencia regla) {
    Record row =
        tx.fetchOne(
            """
            insert into regla_inasistencia
              (tenant_id, dias_correccion, dias_falta_consecutiva, umbral_preaviso, umbral_critico,
               version, actualizada_en, actualizada_por)
            values (?, ?, ?, ?, ?, 1, cast(? as timestamptz), ?)
            returning tenant_id, dias_correccion, dias_falta_consecutiva, umbral_preaviso,
              umbral_critico, version, actualizada_en, actualizada_por
            """,
            tenantId,
            regla.diasCorreccion(),
            regla.diasFaltaConsecutiva(),
            regla.umbralPreaviso(),
            regla.umbralCritico(),
            regla.actualizadaEn(),
            regla.actualizadaPor());
    if (row == null) {
      throw new IllegalStateException("The absence rules insert returned no row");
    }
    return map(row);
  }

  private static ReglaInasistencia map(Record row) {
    return new ReglaInasistencia(
        row.get("tenant_id", UUID.class),
        row.get("dias_correccion", Integer.class),
        row.get("dias_falta_consecutiva", Integer.class),
        row.get("umbral_preaviso", Integer.class),
        row.get("umbral_critico", Integer.class),
        row.get("version", Long.class),
        row.get("actualizada_en", Instant.class),
        row.get("actualizada_por", UUID.class));
  }
}
