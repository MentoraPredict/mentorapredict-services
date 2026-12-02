package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.AccountLinkRepositoryPort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.AccountLink;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Writes a link using the caller's transaction and an explicitly scoped tenant. */
public final class JdbcAccountLinkRepository implements AccountLinkRepositoryPort {
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaction;

  public JdbcAccountLinkRepository(
      DataSource dataSource, PlatformTransactionManager transactionManager) {
    Objects.requireNonNull(dataSource);
    this.jdbc = new JdbcTemplate(dataSource);
    this.transaction = new TransactionTemplate(Objects.requireNonNull(transactionManager));
  }

  @Override
  public boolean saveIfAbsent(AccountLink link) {
    Objects.requireNonNull(link);
    if (!TenantContext.require().equals(link.institutionId())) {
      throw new IllegalArgumentException("Link institution does not match the tenant context.");
    }
    Boolean inserted =
        transaction.execute(
            status -> {
              String existingTenant =
                  jdbc.queryForObject(
                      "select nullif(current_setting('app.tenant_id', true), '')", String.class);
              if (existingTenant != null
                  && !existingTenant.equals(link.institutionId().toString())) {
                throw new IllegalStateException("Transaction already belongs to another tenant.");
              }
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)",
                  String.class,
                  link.institutionId().toString());
              return insert(link);
            });
    return Boolean.TRUE.equals(inserted);
  }

  /** The user and the identity Keycloak knows it by are written together. */
  private boolean insert(AccountLink link) {
    int users =
        jdbc.update(
            """
            INSERT INTO idn.institution_users (tenant_id, person_id, keycloak_user_id, user_id)
            VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING
            """,
            link.institutionId(),
            link.personId(),
            link.keycloakUserId(),
            link.keycloakUserId());
    if (users != 1) {
      return false;
    }
    jdbc.update(
        """
        INSERT INTO idn.external_identities (tenant_id, provider_id, subject, user_id)
        VALUES (?, ?, ?, ?)
        """,
        link.institutionId(),
        AccessProviders.ownAccountsId(link.institutionId()),
        link.keycloakUserId().toString(),
        link.keycloakUserId());
    return true;
  }
}
