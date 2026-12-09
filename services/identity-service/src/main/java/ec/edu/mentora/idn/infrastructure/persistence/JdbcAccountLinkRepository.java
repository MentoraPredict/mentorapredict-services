package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.AccountLink;
import java.util.Objects;

/** Writes a link using the caller's transaction and an explicitly scoped tenant. */
public final class JdbcAccountLinkRepository {
  private final InstitutionJdbc db;

  public JdbcAccountLinkRepository(InstitutionJdbc db) {
    this.db = Objects.requireNonNull(db);
  }

  /** Saves atomically, enforcing one link per person and account within an institution. */
  public boolean saveIfAbsent(AccountLink link) {
    Objects.requireNonNull(link);
    return db.run(link.institutionId(), () -> insert(link));
  }

  /** The user and the identity Keycloak knows it by are written together. */
  private boolean insert(AccountLink link) {
    int users =
        db.jdbc()
            .update(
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
    db.jdbc()
        .update(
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
