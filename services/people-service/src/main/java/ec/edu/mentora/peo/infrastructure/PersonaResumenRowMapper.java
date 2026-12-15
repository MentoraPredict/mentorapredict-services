package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.domain.EstadoPersona;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

final class PersonaResumenRowMapper implements RowMapper<PersonaResumen> {
  @Override
  public PersonaResumen mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
    String roles = Objects.requireNonNull(rs.getString("roles"));
    Set<String> rolesActivos = roles.isBlank() ? Set.of() : Set.of(roles.split(","));
    return new PersonaResumen(
        Objects.requireNonNull(rs.getObject("id", UUID.class)),
        EstadoPersona.valueOf(Objects.requireNonNull(rs.getString("estado"))),
        rolesActivos);
  }
}
