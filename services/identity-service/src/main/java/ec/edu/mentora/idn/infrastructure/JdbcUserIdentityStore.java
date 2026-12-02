package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.UserIdentityStore;
import ec.edu.mentora.idn.domain.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;

/** External identities in PostgreSQL. */
final class JdbcUserIdentityStore implements UserIdentityStore {
  private final InstitutionJdbc db;

  JdbcUserIdentityStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<UUID> findUser(UUID institutionId, ExternalIdentity identity) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select user_id from idn.external_identities"
                        + " where tenant_id = ? and provider_id = ? and subject = ?",
                    (row, index) -> row.getObject(1, UUID.class),
                    institutionId,
                    identity.providerId(),
                    identity.subject())
                .stream()
                .findFirst());
  }
}
