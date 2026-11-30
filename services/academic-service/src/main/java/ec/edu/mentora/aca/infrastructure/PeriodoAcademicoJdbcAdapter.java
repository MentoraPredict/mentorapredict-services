package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for academic periods. */
@Component
@Profile("!test")
public class PeriodoAcademicoJdbcAdapter implements PeriodoAcademicoRepositoryPort {
  private final TenantJdbc jdbc;

  public PeriodoAcademicoJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void guardar(PeriodoAcademico periodo) {
    jdbc.update(
        "insert into periodo_academico (tenant_id, id, codigo, nombre, fecha_inicio, fecha_fin, estado) values (?, ?, ?, ?, ?, ?, ?)",
        periodo.id(),
        periodo.codigo().valor(),
        periodo.nombre(),
        periodo.fechaInicio(),
        periodo.fechaFin(),
        periodo.estado().name());
  }
}
