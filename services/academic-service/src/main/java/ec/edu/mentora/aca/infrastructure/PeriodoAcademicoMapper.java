package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Maps a persisted academic period to its domain representation. */
final class PeriodoAcademicoMapper {
  static final RowMapper<PeriodoAcademico> ROW_MAPPER =
      (rs, row) ->
          new PeriodoAcademico(
              rs.getObject("id", UUID.class),
              new CodigoInstitucional(rs.getString("codigo")),
              rs.getString("nombre"),
              rs.getObject("fecha_inicio", LocalDate.class),
              rs.getObject("fecha_fin", LocalDate.class),
              EstadoPeriodoAcademico.valueOf(rs.getString("estado")),
              rs.getLong("version"));

  private PeriodoAcademicoMapper() {}
}
