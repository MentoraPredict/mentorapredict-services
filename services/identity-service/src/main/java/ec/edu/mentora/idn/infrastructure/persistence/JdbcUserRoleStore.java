package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * User roles in PostgreSQL, isolated by row-level security. A change of roles and the event that
 * announces it are written in the same transaction.
 */
@Component
final class JdbcUserRoleStore implements UserRoleStorePort {
  private final InstitutionJdbc db;

  JdbcUserRoleStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<Set<String>> find(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            exists(institutionId, userId)
                ? Optional.of(roles(institutionId, userId))
                : Optional.<Set<String>>empty());
  }

  @Override
  public void give(UUID institutionId, UUID userId, String role) {
    change(
        institutionId,
        "insert into idn.user_roles (tenant_id, user_id, role) values (?, ?, ?)"
            + " on conflict do nothing",
        userId,
        role);
  }

  @Override
  public void take(UUID institutionId, UUID userId, String role) {
    change(
        institutionId,
        "delete from idn.user_roles where tenant_id = ? and user_id = ? and role = ?",
        userId,
        role);
  }

  /** A statement that changes nothing announces nothing. */
  private void change(UUID institutionId, String statement, UUID userId, String role) {
    db.run(
        institutionId,
        () -> {
          int changed = db.jdbc().update(statement, institutionId, userId, role);
          if (changed > 0) {
            announce(institutionId, userId, role);
          }
          return changed;
        });
  }

  private void announce(UUID institutionId, UUID userId, String role) {
    db.jdbc()
        .update(
            "insert into idn.permission_change_outbox (tenant_id, event_id, user_id, role)"
                + " values (?, ?, ?, ?)",
            institutionId,
            UUID.randomUUID(),
            userId,
            role);
  }

  private boolean exists(UUID institutionId, UUID userId) {
    return !db.jdbc()
        .query(
            "select 1 from idn.institution_users where tenant_id = ? and user_id = ?",
            (row, index) -> 1,
            institutionId,
            userId)
        .isEmpty();
  }

  private Set<String> roles(UUID institutionId, UUID userId) {
    return new HashSet<>(
        db.jdbc()
            .queryForList(
                "select role from idn.user_roles where tenant_id = ? and user_id = ?",
                String.class,
                institutionId,
                userId));
  }
}
