package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import ec.edu.mentora.idn.domain.AccessMethodSetting;
import ec.edu.mentora.idn.domain.AccessMethodType;
import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Keeps one row per access method, isolated by institution through row-level security. */
final class JdbcAccessMethodStore implements AccessMethodStore {
  private final InstitutionJdbc db;

  JdbcAccessMethodStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<AccessMethods> find(UUID institutionId) {
    return db.run(
        institutionId,
        () -> {
          List<AccessMethodSetting> settings =
              db.jdbc()
                  .query(
                      """
                      select method, enabled from idn.institution_access_methods
                      where tenant_id = ? order by sort_order
                      """,
                      (row, index) ->
                          new AccessMethodSetting(
                              AccessMethodType.valueOf(row.getString("method")),
                              row.getBoolean("enabled")),
                      institutionId);
          return settings.isEmpty() ? Optional.empty() : Optional.of(new AccessMethods(settings));
        });
  }

  @Override
  public void save(UUID institutionId, AccessMethods methods) {
    db.run(
        institutionId,
        () -> {
          List<AccessMethodSetting> settings = methods.settings();
          for (int order = 0; order < settings.size(); order++) {
            AccessMethodSetting setting = settings.get(order);
            db.jdbc()
                .update(
                    """
                    insert into idn.institution_access_methods
                      (tenant_id, method, enabled, sort_order)
                    values (?, ?, ?, ?)
                    on conflict (tenant_id, method)
                    do update set enabled = excluded.enabled, sort_order = excluded.sort_order
                    """,
                    institutionId,
                    setting.type().name(),
                    setting.enabled(),
                    order);
          }
          return Boolean.TRUE;
        });
  }

  @Override
  public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
    return db.run(
        institutionId,
        () -> {
          db.jdbc()
              .query(
                  "select pg_advisory_xact_lock(hashtextextended(?, 0))",
                  row -> {},
                  "idn:access-methods:" + institutionId);
          return operation.get();
        });
  }
}
