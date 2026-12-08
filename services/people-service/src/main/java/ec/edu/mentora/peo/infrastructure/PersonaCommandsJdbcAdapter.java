package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.Persona;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PersonaCommandsJdbcAdapter implements PersonaCommandsPort {
  private final TenantJdbc jdbc;

  public PersonaCommandsJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void crear(Persona persona) {
    jdbc.update(
        "insert into persona (tenant_id, id, datos_cifrados, estado) values (?, ?, ?, ?)",
        persona.id(),
        persona.datos().valor(),
        persona.estado().name());
  }

  @Override
  @Transactional
  public boolean actualizarDatos(UUID personaId, DatosPersonalesCifrados datos) {
    return jdbc.update(
            "with tenant(tenant_id) as (select ?::uuid) "
                + "update persona p set datos_cifrados = ? from tenant t "
                + "where p.tenant_id = t.tenant_id and p.id = ?",
            datos.valor(),
            personaId)
        == 1;
  }
}
