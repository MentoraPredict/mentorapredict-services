package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

/** Writes only inside the business transaction; it never publishes messages. */
@Component
@Profile("!test")
public class OutboxAcademicoJdbcAdapter implements EventosAcademicosPort {
  private final JdbcTemplate jdbc;
  private final ObjectWriter json;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "Spring manages the transactional JdbcTemplate.")
  public OutboxAcademicoJdbcAdapter(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json.writer();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void periodoActivado(PeriodoAcademico p) {
    insertar(
        new Datos(
            "PERIODO",
            p.id(),
            p.version(),
            "PeriodoActivado",
            Map.of(
                "fechaInicio",
                p.fechaInicio().toString(),
                "fechaFin",
                p.fechaFin().toString(),
                "estado",
                p.estado().name())));
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void periodoCerrado(PeriodoAcademico p) {
    insertar(
        new Datos(
            "PERIODO", p.id(), p.version(), "PeriodoCerrado", Map.of("estado", p.estado().name())));
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void paraleloCreado(ParaleloGrupo g) {
    insertar(
        new Datos(
            "GRUPO",
            g.id(),
            g.version(),
            "ParaleloCreado",
            Map.of(
                "periodoId",
                g.periodoAcademicoId().toString(),
                "cursoId",
                g.gradoCursoId().toString(),
                "codigo",
                g.codigo().valor(),
                "capacidad",
                g.cupo().capacidad())));
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void capacidadActualizada(ParaleloGrupo g) {
    insertar(
        new Datos(
            "GRUPO",
            g.id(),
            g.version(),
            "CapacidadActualizada",
            Map.of("capacidad", g.cupo().capacidad(), "ocupados", g.cupo().ocupados())));
  }

  private void insertar(Datos datos) {
    UUID tenant = TenantContext.require();
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
    jdbc.update(
        "insert into aca_outbox"
            + " (tenant_id,event_id,aggregate_type,aggregate_id,aggregate_version,event_type,schema_version,occurred_at,correlation_id,payload)"
            + " values (?,?,?,?,?,?,1,?,?,?::jsonb)",
        tenant,
        UUID.randomUUID(),
        datos.tipoAgregado(),
        datos.agregado(),
        datos.version(),
        datos.tipo(),
        Timestamp.from(Instant.now()),
        CorrelationContext.current().orElse(null),
        json.writeValueAsString(datos.payload()));
  }

  private record Datos(
      String tipoAgregado, UUID agregado, long version, String tipo, Map<String, ?> payload) {}
}
