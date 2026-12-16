package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Keeps one row per provider, isolated by institution through row-level security. */
@Component
final class JdbcAccessProviderStore implements AccessProviderStorePort {
  private final InstitutionJdbc db;
  private final HistoryStatements history;

  JdbcAccessProviderStore(InstitutionJdbc db, HistoryStatements history) {
    this.db = db;
    this.history = history;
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
          UUID author = SignedInSubject.current();
          List<AccessProvider> before =
              read(institutionId)
                  .orElseGet(() -> AccessProviders.initial(institutionId))
                  .providers();
          List<AccessProvider> all = providers.providers();
          for (int order = 0; order < all.size(); order++) {
            write(institutionId, all.get(order), order);
            if (author != null) {
              remember(institutionId, author, before, all.get(order), order);
            }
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

  /** Writes in the history of a provider that it was added, enabled, disabled or moved. */
  @SuppressWarnings("checkstyle:ParameterNumber") // What a history entry is made of.
  private void remember(
      UUID institutionId, UUID author, List<AccessProvider> before, AccessProvider now, int order) {
    int previousOrder = 0;
    while (previousOrder < before.size() && !before.get(previousOrder).id().equals(now.id())) {
      previousOrder++;
    }
    if (previousOrder == before.size()) {
      history.append(institutionId, HistoryRecord.providerCreated(now.id(), author, now.name()));
      return;
    }
    List<FieldChange> changes = new ArrayList<>();
    boolean wasEnabled = before.get(previousOrder).enabled();
    if (wasEnabled != now.enabled()) {
      changes.add(new FieldChange("enabled", state(wasEnabled), state(now.enabled())));
    }
    if (previousOrder != order) {
      changes.add(
          new FieldChange(
              "position", String.valueOf(previousOrder + 1), String.valueOf(order + 1)));
    }
    if (!changes.isEmpty()) {
      history.append(institutionId, HistoryRecord.providerUpdated(now.id(), author, changes));
    }
  }

  /** How the screens say whether something is on. */
  private static String state(boolean enabled) {
    return enabled ? "Activo" : "Desactivado";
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
