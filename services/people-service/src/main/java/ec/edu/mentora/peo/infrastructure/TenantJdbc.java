package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * JDBC gateway that prepends the authenticated tenant and sets RLS context in the active
 * transaction.
 */
@org.springframework.stereotype.Component
public final class TenantJdbc {
  private final JdbcTemplate jdbc;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "Spring manages the shared JdbcTemplate; it is a configured infrastructure collaborator, not mutable domain state.")
  public TenantJdbc(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public int update(String sql, Object... argumentos) {
    UUID tenantId = prepararTenant();
    return jdbc.update(sql, argumentosConTenant(tenantId, argumentos));
  }

  public <T> List<T> query(String sql, RowMapper<T> mapper, Object... argumentos) {
    UUID tenantId = prepararTenant();
    return jdbc.query(sql, mapper, argumentosConTenant(tenantId, argumentos));
  }

  public <T> @Nullable T queryForObject(String sql, Class<T> tipo, Object... argumentos) {
    UUID tenantId = prepararTenant();
    return jdbc.queryForObject(sql, tipo, argumentosConTenant(tenantId, argumentos));
  }

  private UUID prepararTenant() {
    UUID tenantId = TenantContext.require();
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
    return tenantId;
  }

  private Object[] argumentosConTenant(UUID tenantId, Object[] argumentos) {
    List<Object> lista = new ArrayList<>(argumentos.length + 1);
    lista.add(tenantId);
    lista.addAll(List.of(argumentos));
    return lista.toArray();
  }
}
