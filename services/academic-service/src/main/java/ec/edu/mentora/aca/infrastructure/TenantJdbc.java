package ec.edu.mentora.aca.infrastructure;

import ec.edu.mentora.aca.application.DuplicidadAcademicaException;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Executes one tenant-scoped statement with the trusted context set inside its transaction. */
@Component
@Profile("!test")
public class TenantJdbc {
  @SuppressFBWarnings(
      value = "EI2",
      justification =
          "The injected JdbcTemplate is an infrastructure collaborator, not a domain value.")
  private final JdbcTemplate jdbc;

  public TenantJdbc(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional
  public int update(String sql, Object... arguments) {
    UUID tenantId = TenantContext.require();
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
    Object[] parameters = new Object[arguments.length + 1];
    parameters[0] = tenantId;
    System.arraycopy(arguments, 0, parameters, 1, arguments.length);
    try {
      return jdbc.update(sql, parameters);
    } catch (DuplicateKeyException ex) {
      throw new DuplicidadAcademicaException("An academic record already exists");
    }
  }
}
