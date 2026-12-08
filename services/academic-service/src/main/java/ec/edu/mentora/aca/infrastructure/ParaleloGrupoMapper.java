package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.CupoAcademico;
import ec.edu.mentora.aca.domain.EstadoGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Maps a persisted parallel/group to its domain representation. */
final class ParaleloGrupoMapper {
  static final RowMapper<ParaleloGrupo> ROW_MAPPER =
      (rs, row) ->
          new ParaleloGrupo(
              rs.getObject("id", UUID.class),
              rs.getObject("periodo_id", UUID.class),
              rs.getObject("curso_id", UUID.class),
              new CodigoInstitucional(rs.getString("codigo")),
              new CupoAcademico(rs.getInt("capacidad"), rs.getInt("ocupados")),
              EstadoGrupo.valueOf(rs.getString("estado")),
              rs.getLong("version"));

  private ParaleloGrupoMapper() {}
}
