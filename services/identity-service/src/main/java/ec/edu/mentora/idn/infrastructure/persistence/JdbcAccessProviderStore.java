package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Keeps one row per provider, isolated by institution through row-level security. */
@Component
final class JdbcAccessProviderStore implements AccessProviderStorePort {
  private final InstitutionJdbc db;

  JdbcAccessProviderStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<AccessProviders> find(UUID institutionId) {
    return db.run(institutionId, () -> read(institutionId));
  }

  @Override
  public void save(UUID institutionId, AccessProviders providers) {
    db.run(
        institutionId,
        () -> {
          List<AccessProvider> all = providers.providers();
          for (int order = 0; order < all.size(); order++) {
            write(institutionId, all.get(order), order);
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
                  "idn:access-providers:" + institutionId);
          return operation.get();
        });
  }

  private Optional<AccessProviders> read(UUID institutionId) {
    List<AccessProvider> providers =
        db.jdbc()
            .query(
                """
                select provider_id, kind, name, enabled from idn.access_providers
                where tenant_id = ? order by sort_order
                """,
                (row, index) ->
                    new AccessProvider(
                        row.getObject("provider_id", UUID.class),
                        ProviderKind.valueOf(row.getString("kind")),
                        row.getString("name"),
                        row.getBoolean("enabled")),
                institutionId);
    return providers.isEmpty() ? Optional.empty() : Optional.of(new AccessProviders(providers));
  }

  private void write(UUID institutionId, AccessProvider provider, int order) {
    db.jdbc()
        .update(
            """
            insert into idn.access_providers
              (tenant_id, provider_id, kind, name, enabled, sort_order)
            values (?, ?, ?, ?, ?, ?)
            on conflict (tenant_id, provider_id)
            do update set enabled = excluded.enabled, sort_order = excluded.sort_order
            """,
            institutionId,
            provider.id(),
            provider.kind().name(),
            provider.name(),
            provider.enabled(),
            order);
  }
}
