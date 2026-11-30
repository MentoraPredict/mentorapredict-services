package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for groups/parallels and their capacity. */
@Component
@Profile("!test")
public class ParaleloGrupoJdbcAdapter implements ParaleloGrupoRepositoryPort {
  private final TenantJdbc jdbc;

  public ParaleloGrupoJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void guardar(ParaleloGrupo grupo) {
    jdbc.update(
        "insert into paralelo_grupo (tenant_id, id, periodo_id, curso_id, codigo, capacidad, ocupados, estado) values (?, ?, ?, ?, ?, ?, ?, ?)",
        grupo.id(),
        grupo.periodoAcademicoId(),
        grupo.gradoCursoId(),
        grupo.codigo().valor(),
        grupo.cupo().capacidad(),
        grupo.cupo().ocupados(),
        grupo.estado().name());
  }
}
