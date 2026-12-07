package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for academic periods. */
@Component
@Profile("!test")
public class PeriodoAcademicoJdbcAdapter implements PeriodoAcademicoRepositoryPort {
  private final TenantJdbc jdbc;
  private final TenantJdbcQuery consultas;

  public PeriodoAcademicoJdbcAdapter(TenantJdbc jdbc, TenantJdbcQuery consultas) {
    this.jdbc = jdbc;
    this.consultas = consultas;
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

  @Override
  public Optional<PeriodoAcademico> buscar(UUID id) {
    return consultas
        .query(
            "select id, codigo, nombre, fecha_inicio, fecha_fin, estado from periodo_academico where tenant_id = ? and id = ?",
            PeriodoAcademicoMapper.ROW_MAPPER,
            id)
        .stream()
        .findFirst();
  }

  @Override
  public List<PeriodoAcademico> listar() {
    return consultas.query(
        "select id, codigo, nombre, fecha_inicio, fecha_fin, estado from periodo_academico where tenant_id = ? order by fecha_inicio, codigo",
        PeriodoAcademicoMapper.ROW_MAPPER);
  }

  @Override
  public int actualizarSiPlanificado(PeriodoAcademico periodo) {
    return jdbc.update(
        "with tenant as (select ?::uuid as tenant_id) update periodo_academico p set codigo = ?, nombre = ?, fecha_inicio = ?, fecha_fin = ?, estado = ? from tenant where p.tenant_id = tenant.tenant_id and p.id = ? and p.estado = 'PLANIFICADO'",
        periodo.codigo().valor(),
        periodo.nombre(),
        periodo.fechaInicio(),
        periodo.fechaFin(),
        periodo.estado().name(),
        periodo.id());
  }
}
