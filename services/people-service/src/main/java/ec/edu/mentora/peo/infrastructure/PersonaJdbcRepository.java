package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.port.out.PersonaRepositoryPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL adapter. Each operation resolves the authenticated tenant in its transaction. */
@Repository
public class PersonaJdbcRepository implements PersonaRepositoryPort {
  private final JdbcTemplate jdbc;

  public PersonaJdbcRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public void guardar(Persona persona) {
    establecerTenant();
    jdbc.update(
        "insert into persona (tenant_id, id, datos_cifrados, estado) values (?, ?, ?, ?) "
            + "on conflict (tenant_id, id) do update set datos_cifrados = excluded.datos_cifrados, estado = excluded.estado",
        TenantContext.require(), persona.id(), persona.datos().valor(), persona.estado().name());
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Persona> buscar(UUID personaId) {
    establecerTenant();
    return jdbc.query(
        "select id, datos_cifrados, estado from persona where tenant_id = ? and id = ?",
        rs -> {
          if (!rs.next()) return Optional.empty();
          return Optional.of(
              new Persona(
                  rs.getObject("id", UUID.class),
                  new DatosPersonalesCifrados(rs.getBytes("datos_cifrados")),
                  EstadoPersona.valueOf(rs.getString("estado"))));
        },
        TenantContext.require(),
        personaId);
  }

  @Override
  @Transactional
  public void guardarPerfil(PerfilEstudiante perfil) {
    establecerTenant();
    jdbc.update(
        "insert into perfil_estudiante (tenant_id, persona_id, codigo_institucional, estado) values (?, ?, ?, ?) "
            + "on conflict (tenant_id, persona_id) do update set codigo_institucional = excluded.codigo_institucional, estado = excluded.estado",
        TenantContext.require(), perfil.personaId(), perfil.codigoInstitucional(), perfil.estado().name());
  }

  @Override
  @Transactional
  public void guardarPerfil(PerfilDocente perfil) {
    establecerTenant();
    jdbc.update(
        "insert into perfil_docente (tenant_id, persona_id, codigo_institucional, estado) values (?, ?, ?, ?) "
            + "on conflict (tenant_id, persona_id) do update set codigo_institucional = excluded.codigo_institucional, estado = excluded.estado",
        TenantContext.require(), perfil.personaId(), perfil.codigoInstitucional(), perfil.estado().name());
  }

  @Override
  @Transactional
  public void guardarPerfil(PerfilRepresentante perfil) {
    establecerTenant();
    jdbc.update(
        "insert into perfil_representante (tenant_id, persona_id, estado) values (?, ?, ?) "
            + "on conflict (tenant_id, persona_id) do update set estado = excluded.estado",
        TenantContext.require(), perfil.personaId(), perfil.estado().name());
  }

  @Override
  @Transactional
  public void guardarVinculo(VinculoEstudianteRepresentante vinculo) {
    establecerTenant();
    jdbc.update(
        "insert into vinculo_estudiante_representante (tenant_id, estudiante_id, representante_id, tipo, principal) values (?, ?, ?, ?, ?) "
            + "on conflict (tenant_id, estudiante_id, representante_id) do update set tipo = excluded.tipo, principal = excluded.principal",
        TenantContext.require(), vinculo.estudianteId(), vinculo.representanteId(),
        vinculo.tipo().name(), vinculo.principal());
  }

  private void establecerTenant() {
    UUID tenant = TenantContext.require();
    jdbc.queryForObject("select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
  }
}
