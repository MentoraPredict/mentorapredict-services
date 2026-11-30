package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.NivelEducativo;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL persistence adapter for education levels. */
@Component
@Profile("!test")
public class NivelEducativoJdbcAdapter implements NivelEducativoRepositoryPort {
  private final TenantJdbc jdbc;

  public NivelEducativoJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void guardar(NivelEducativo nivel) {
    jdbc.update(
        "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) values (?, ?, ?, ?, ?, ?)",
        nivel.id(),
        nivel.codigo().valor(),
        nivel.nombre(),
        nivel.orden(),
        nivel.estado().name());
  }
}
