package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.idn.domain.account.SignInRecord;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** The audit of passwords and sessions, to which rows are only added. */
@Component
final class JdbcSignInRecords implements SignInRecordPort {
  private final InstitutionJdbc db;

  JdbcSignInRecords(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public void save(UUID institutionId, SignInRecord entry, @Nullable String source) {
    db.run(
        institutionId,
        () ->
            db.jdbc()
                .update(
                    """
                    insert into idn.local_sign_ins
                        (tenant_id, username, user_id, action, outcome, source)
                    values (?, ?, ?, ?, ?, ?)
                    """,
                    institutionId,
                    entry.username(),
                    entry.userId(),
                    entry.action().name(),
                    entry.outcome().name(),
                    source));
  }

  @Override
  public int refusalsFrom(UUID institutionId, String source, Instant moment) {
    return db.run(
        institutionId,
        () ->
            Objects.requireNonNull(
                db.jdbc()
                    .queryForObject(
                        """
                        select count(*) from idn.local_sign_ins
                        where tenant_id = ? and source = ? and occurred_at > ?
                          and outcome in ('REFUSED', 'LOCKED')
                        """,
                        Integer.class,
                        institutionId,
                        source,
                        OffsetDateTime.ofInstant(moment, ZoneOffset.UTC))));
  }
}
