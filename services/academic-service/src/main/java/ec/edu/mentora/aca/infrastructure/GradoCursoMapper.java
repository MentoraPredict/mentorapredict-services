package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.GradoCurso;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Maps a persisted grade/course to its domain representation. */
final class GradoCursoMapper {
  static final RowMapper<GradoCurso> ROW_MAPPER =
      (rs, row) ->
          new GradoCurso(
              rs.getObject("id", UUID.class),
              rs.getObject("nivel_id", UUID.class),
              new CodigoInstitucional(rs.getString("codigo")),
              rs.getString("nombre"),
              rs.getInt("orden"),
              EstadoCurso.valueOf(rs.getString("estado")));

  private GradoCursoMapper() {}
}
