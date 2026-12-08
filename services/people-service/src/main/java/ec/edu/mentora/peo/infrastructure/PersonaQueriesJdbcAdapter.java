package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PaginaPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PersonaQueriesJdbcAdapter implements PersonaQueriesPort {
  private static final String PERSONA_SELECT =
      "select p.id, p.estado, concat_ws(',', "
          + "case when exists (select 1 from perfil_estudiante pe where pe.tenant_id=p.tenant_id and pe.persona_id=p.id and pe.estado='ACTIVO') then 'ESTUDIANTE' end, "
          + "case when exists (select 1 from perfil_docente pd where pd.tenant_id=p.tenant_id and pd.persona_id=p.id and pd.estado='ACTIVO') then 'DOCENTE' end, "
          + "case when exists (select 1 from perfil_representante pr where pr.tenant_id=p.tenant_id and pr.persona_id=p.id and pr.estado='ACTIVO') then 'REPRESENTANTE' end) as roles "
          + "from persona p where ";
  private final TenantJdbc jdbc;
  private final PersonaResumenRowMapper mapper = new PersonaResumenRowMapper();
  private final PersonasPaginadasJdbc paginadas;

  public PersonaQueriesJdbcAdapter(TenantJdbc jdbc) {
    this.jdbc = jdbc;
    this.paginadas = new PersonasPaginadasJdbc(jdbc, PERSONA_SELECT);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<PersonaResumen> buscar(UUID personaId) {
    List<PersonaResumen> resultado =
        jdbc.query(PERSONA_SELECT + "p.tenant_id = ? and p.id = ?", mapper, personaId);
    return resultado.stream().findFirst();
  }

  @Override
  @Transactional(readOnly = true)
  public PaginaPersonas listar(FiltroPersonas filtro) {
    return paginadas.listar(filtro);
  }
}
