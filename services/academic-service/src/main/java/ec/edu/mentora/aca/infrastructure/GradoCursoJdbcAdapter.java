package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.domain.GradoCurso;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for grades and courses. */
@Component
@Profile("!test")
public class GradoCursoJdbcAdapter implements GradoCursoRepositoryPort {
  private final TenantJdbc jdbc;

  public GradoCursoJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void guardar(GradoCurso curso) {
    jdbc.update(
        "insert into grado_curso (tenant_id, id, nivel_id, codigo, nombre, orden, estado) values (?, ?, ?, ?, ?, ?, ?)",
        curso.id(),
        curso.nivelEducativoId(),
        curso.codigo().valor(),
        curso.nombre(),
        curso.orden(),
        curso.estado().name());
  }
}
