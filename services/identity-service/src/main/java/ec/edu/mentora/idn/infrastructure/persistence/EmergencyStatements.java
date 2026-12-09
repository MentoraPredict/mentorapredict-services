package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/** The writes of the emergency accounts, inside the transaction of the caller. */
final class EmergencyStatements {
  private static final Logger LOG = LoggerFactory.getLogger(EmergencyStatements.class);

  private EmergencyStatements() {}

  static int save(JdbcTemplate jdbc, UUID institutionId, EmergencyAccount account) {
    var lockedUntil = account.failures().lockedUntil();
    return jdbc.update(
        """
        insert into idn.emergency_accounts (tenant_id, account_id, username, active,
            password_hash, second_factor, last_used_step, failed_attempts, locked_until)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (tenant_id, account_id) do update set active = excluded.active,
            password_hash = excluded.password_hash, second_factor = excluded.second_factor,
            last_used_step = excluded.last_used_step,
            failed_attempts = excluded.failed_attempts, locked_until = excluded.locked_until
        """,
        institutionId,
        account.id(),
        account.username().value(),
        account.active(),
        account.factors().passwordHash(),
        account.factors().sealedSecondFactor(),
        account.factors().lastUsedStep(),
        account.failures().count(),
        lockedUntil == null ? null : OffsetDateTime.ofInstant(lockedUntil, ZoneOffset.UTC));
  }

  /** Records a use and logs it: every use of an emergency account is worth an alert. */
  static int record(JdbcTemplate jdbc, UUID institutionId, EmergencyUse use) {
    LOG.warn(
        "Emergency account use: institution={} action={} outcome={}",
        institutionId,
        use.action(),
        use.outcome());
    return jdbc.update(
        "insert into idn.emergency_uses (tenant_id, username, account_id, action, outcome)"
            + " values (?, ?, ?, ?, ?)",
        institutionId,
        use.username().value(),
        use.accountId(),
        use.action().name(),
        use.outcome().name());
  }
}
