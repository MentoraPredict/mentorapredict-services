package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PerfilesJdbcAdapter implements PerfilesRepositoryPort {
  private final TenantJdbc jdbc;

  public PerfilesJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void guardar(PerfilEstudiante perfil) {
    jdbc.update(
        "insert into perfil_estudiante (tenant_id, persona_id, codigo_institucional, estado) values (?, ?, ?, ?) "
            + "on conflict (tenant_id, persona_id) do update set codigo_institucional = excluded.codigo_institucional, estado = excluded.estado",
        perfil.personaId(),
        perfil.codigoInstitucional(),
        perfil.estado().name());
  }

  @Override
  @Transactional
  public void guardar(PerfilDocente perfil) {
    jdbc.update(
        "insert into perfil_docente (tenant_id, persona_id, codigo_institucional, estado) values (?, ?, ?, ?) "
            + "on conflict (tenant_id, persona_id) do update set codigo_institucional = excluded.codigo_institucional, estado = excluded.estado",
        perfil.personaId(),
        perfil.codigoInstitucional(),
        perfil.estado().name());
  }

  @Override
  @Transactional
  public void guardar(PerfilRepresentante perfil) {
    jdbc.update(
        "insert into perfil_representante (tenant_id, persona_id, estado) values (?, ?, ?) "
            + "on conflict (tenant_id, persona_id) do update set estado = excluded.estado",
        perfil.personaId(),
        perfil.estado().name());
  }
}
