package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Minimal local copy of the people service's registration state. */
@Component
public final class JdbcPersonProjection implements PersonLookupPort {
  private final InstitutionJdbc db;

  public JdbcPersonProjection(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public boolean existsInInstitution(UUID institutionId, UUID personId) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    """
                    select registered from idn.known_people
                    where tenant_id = ? and person_id = ? for share
                    """,
                    (row, index) -> row.getBoolean(1),
                    institutionId,
                    personId)
                .stream()
                .findFirst()
                .orElse(false));
  }

  public void apply(UUID institutionId, UUID personId, long revision, boolean registered) {
    db.run(
        institutionId,
        () ->
            db.jdbc()
                .update(
                    """
                    insert into idn.known_people (tenant_id, person_id, revision, registered)
                    values (?, ?, ?, ?)
                    on conflict (tenant_id, person_id) do update
                    set revision = excluded.revision, registered = excluded.registered
                    where idn.known_people.revision < excluded.revision
                    """,
                    institutionId,
                    personId,
                    revision,
                    registered));
  }
}
