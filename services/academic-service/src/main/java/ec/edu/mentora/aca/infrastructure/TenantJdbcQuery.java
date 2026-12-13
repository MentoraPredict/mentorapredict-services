package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads through PostgreSQL with the authenticated tenant established inside the read transaction.
 */
@Component
@Profile("!test")
public class TenantJdbcQuery {
  @SuppressFBWarnings(
      value = "EI2",
      justification =
          "The injected JdbcTemplate is an infrastructure collaborator, not a domain value.")
  private final JdbcTemplate jdbc;

  public TenantJdbcQuery(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public <T> List<T> query(String sql, RowMapper<T> mapper, Object... arguments) {
    Object tenantId = TenantContext.require();
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
    Object[] parameters = new Object[arguments.length + 1];
    parameters[0] = tenantId;
    System.arraycopy(arguments, 0, parameters, 1, arguments.length);
    return jdbc.query(sql, mapper, parameters);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public <T> List<T> queryParaValidar(String sql, RowMapper<T> mapper, Object... arguments) {
    return query(sql, mapper, arguments);
  }

  @Transactional(readOnly = true)
  public <T> List<T> pagina(
      String sql, RowMapper<T> mapper, SolicitudPagina solicitud, Object... filtros) {
    var despuesDe = solicitud.despuesDe();
    Object[] parametros = new Object[filtros.length + (despuesDe.isPresent() ? 2 : 1)];
    System.arraycopy(filtros, 0, parametros, 0, filtros.length);
    if (despuesDe.isPresent()) {
      parametros[filtros.length] = despuesDe.orElseThrow();
    }
    parametros[parametros.length - 1] = solicitud.tamano() + 1;
    return query(
        sql + (despuesDe.isPresent() ? " and id > ?" : "") + " order by id limit ?",
        mapper,
        parametros);
  }
}
