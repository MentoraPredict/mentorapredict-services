package ec.edu.mentora.aca.infrastructure.outbox;

import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@ConditionalOnProperty(name = "aca.events.relay-enabled", havingValue = "true")
public class ReservasAcademicasJdbc {
  private final JdbcTemplate jdbc;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "Spring manages the transactional JdbcTemplate.")
  public ReservasAcademicasJdbc(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Optional<EventoReservado> reservar(UUID reserva, int segundos) {
    UUID tenant = establecerTenant();
    if (segundos < 1 || segundos > 300) {
      throw new IllegalArgumentException("Invalid lease");
    }
    return jdbc
        .query(
            """
            with elegido as (
              select e.tenant_id, e.event_id from aca_outbox e
              where e.tenant_id = ? and e.published_at is null and e.retry_after <= clock_timestamp()
                and (e.reserved_until is null or e.reserved_until <= clock_timestamp())
                and not exists (select 1 from aca_outbox anterior
                  where anterior.tenant_id = e.tenant_id and anterior.aggregate_type = e.aggregate_type
                    and anterior.aggregate_id = e.aggregate_id and anterior.published_at is null
                    and anterior.aggregate_version < e.aggregate_version)
              order by e.occurred_at, e.event_id for update of e skip locked limit 1
            ) update aca_outbox e set reservation_id = ?,
              reserved_until = clock_timestamp() + (? * interval '1 second')
            from elegido where e.tenant_id = elegido.tenant_id and e.event_id = elegido.event_id
            returning e.*
            """,
            (rs, fila) -> mapear(rs, tenant, reserva),
            tenant,
            reserva,
            segundos)
        .stream()
        .findFirst();
  }

  private static EventoReservado mapear(java.sql.ResultSet rs, UUID tenant, UUID reserva)
      throws java.sql.SQLException {
    return new EventoReservado(
        tenant,
        java.util.Objects.requireNonNull(rs.getObject("event_id", UUID.class)),
        reserva,
        java.util.Objects.requireNonNull(rs.getString("aggregate_type")),
        java.util.Objects.requireNonNull(rs.getObject("aggregate_id", UUID.class)),
        rs.getLong("aggregate_version"),
        java.util.Objects.requireNonNull(rs.getString("event_type")),
        rs.getInt("schema_version"),
        java.util.Objects.requireNonNull(rs.getTimestamp("occurred_at")).toInstant(),
        Optional.ofNullable(rs.getString("correlation_id")),
        java.util.Objects.requireNonNull(rs.getString("payload")));
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean confirmar(UUID evento, UUID reserva) {
    UUID tenant = establecerTenant();
    return jdbc.update(
            "update aca_outbox set published_at=clock_timestamp(), attempts=attempts+1,"
                + " reservation_id=null, reserved_until=null where tenant_id=? and event_id=? and"
                + " reservation_id=? and reserved_until>clock_timestamp() and published_at is null",
            tenant,
            evento,
            reserva)
        == 1;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean fallar(UUID evento, UUID reserva, int segundos) {
    UUID tenant = establecerTenant();
    if (segundos < 1 || segundos > 3600) {
      throw new IllegalArgumentException("Invalid retry delay");
    }
    return jdbc.update(
            "update aca_outbox set attempts=attempts+1, reservation_id=null, reserved_until=null,"
                + " retry_after=clock_timestamp() + (? * interval '1 second') where tenant_id=? and"
                + " event_id=? and reservation_id=? and reserved_until>clock_timestamp() and"
                + " published_at is null",
            segundos,
            tenant,
            evento,
            reserva)
        == 1;
  }

  private UUID establecerTenant() {
    UUID tenant = TenantContext.require();
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
    return tenant;
  }
}
