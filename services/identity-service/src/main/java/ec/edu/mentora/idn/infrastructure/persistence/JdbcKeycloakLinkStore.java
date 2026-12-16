package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The links with Keycloak in PostgreSQL. */
@Component
final class JdbcKeycloakLinkStore implements KeycloakLinkStorePort {
  private final InstitutionJdbc db;
  private final HistoryStatements history;

  JdbcKeycloakLinkStore(InstitutionJdbc db, HistoryStatements history) {
    this.db = db;
    this.history = history;
  }

  @Override
  public Optional<String> subjectOf(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .queryForList(
                    "select subject from idn.external_identities"
                        + " where tenant_id = ? and user_id = ? and provider_id = ?",
                    String.class,
                    institutionId,
                    userId,
                    AccessProviders.ownAccountsId(institutionId))
                .stream()
                .findFirst());
  }

  @Override
  public Optional<UUID> userOf(UUID institutionId, String subject) {
    return db.run(institutionId, () -> holder(institutionId, subject).stream().findFirst());
  }

  @Override
  public Optional<UUID> userNamed(UUID institutionId, String username) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .queryForList(
                    "select user_id from idn.local_accounts where tenant_id = ? and username = ?",
                    UUID.class,
                    institutionId,
                    username)
                .stream()
                .findFirst());
  }

  @Override
  public LinkOutcome link(
      UUID institutionId, UUID userId, KeycloakAccount account, HistoryRecord record) {
    String subject = account.subject();
    return db.run(
        institutionId,
        () -> {
          if (!exists(institutionId, userId)) {
            return LinkOutcome.USER_NOT_FOUND;
          }
          if (holder(institutionId, subject).stream().anyMatch(other -> !other.equals(userId))) {
            return LinkOutcome.ACCOUNT_IN_USE;
          }
          delete(institutionId, userId);
          db.jdbc()
              .update(
                  "insert into idn.external_identities (tenant_id, provider_id, subject, user_id)"
                      + " values (?, ?, ?, ?)",
                  institutionId,
                  AccessProviders.ownAccountsId(institutionId),
                  subject,
                  userId);
          keepNames(institutionId, userId, account);
          history.append(institutionId, record);
          return LinkOutcome.LINKED;
        });
  }

  @Override
  public void unlink(UUID institutionId, UUID userId, HistoryRecord record) {
    db.run(
        institutionId,
        () -> {
          if (delete(institutionId, userId) > 0) {
            forgetUsername(institutionId, userId);
            history.append(institutionId, record);
          }
          return Boolean.TRUE;
        });
  }

  /** Names already given by the institution are not replaced by those of the account. */
  private void keepNames(UUID institutionId, UUID userId, KeycloakAccount account) {
    db.jdbc()
        .update(
            """
            insert into idn.user_profiles (tenant_id, user_id, username, first_name, surname)
            values (?, ?, ?,
                    nullif(btrim(left(?, 60)), ''), nullif(btrim(left(?, 60)), ''))
            on conflict (tenant_id, user_id) do update set
              username = excluded.username,
              first_name = coalesce(user_profiles.first_name, excluded.first_name),
              surname = coalesce(user_profiles.surname, excluded.surname)
            """,
            institutionId,
            userId,
            account.username(),
            account.firstName(),
            account.lastName());
  }

  private void forgetUsername(UUID institutionId, UUID userId) {
    db.jdbc()
        .update(
            "update idn.user_profiles set username = null where tenant_id = ? and user_id = ?",
            institutionId,
            userId);
  }

  private boolean exists(UUID institutionId, UUID userId) {
    return !db.jdbc()
        .queryForList(
            "select user_id from idn.institution_users where tenant_id = ? and user_id = ?",
            UUID.class,
            institutionId,
            userId)
        .isEmpty();
  }

  private List<UUID> holder(UUID institutionId, String subject) {
    return db.jdbc()
        .queryForList(
            "select user_id from idn.external_identities"
                + " where tenant_id = ? and provider_id = ? and subject = ?",
            UUID.class,
            institutionId,
            AccessProviders.ownAccountsId(institutionId),
            subject);
  }

  private int delete(UUID institutionId, UUID userId) {
    return db.jdbc()
        .update(
            "delete from idn.external_identities"
                + " where tenant_id = ? and user_id = ? and provider_id = ?",
            institutionId,
            userId,
            AccessProviders.ownAccountsId(institutionId));
  }
}
