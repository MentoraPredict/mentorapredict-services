package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.NivelEducativo;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Maps a persisted education level to its domain representation. */
final class NivelEducativoMapper {
  static final RowMapper<NivelEducativo> ROW_MAPPER =
      (rs, row) ->
          new NivelEducativo(
              rs.getObject("id", UUID.class),
              new CodigoInstitucional(rs.getString("codigo")),
              rs.getString("nombre"),
              rs.getInt("orden"),
              EstadoNivelEducativo.valueOf(rs.getString("estado")));

  private NivelEducativoMapper() {}
}
