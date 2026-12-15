package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.Regime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Keeps the institution in PostgreSQL, under row level security by {@code tenant_id}. */
final class JdbcInstitutionStore implements InstitutionStorePort {
  private final InstitutionJdbc db;

  JdbcInstitutionStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<UUID> installedId() {
    // The table that names the institution has no tenant: it is what says which one it is.
    return db.outsideTenant(
        () ->
            db
                .jdbc()
                .query(
                    "select institution_id from ten.installation",
                    (row, number) -> row.getObject(1, UUID.class))
                .stream()
                .findFirst());
  }

  @Override
  public void install(Institution institution, List<InstitutionModule> modules) {
    UUID id = institution.id();
    inInstitution(
        id,
        () -> {
          db.jdbc().update("insert into ten.installation (institution_id) values (?)", id);
          InstitutionProfile profile = institution.profile();
          db.jdbc()
              .update(
                  "insert into ten.institution (tenant_id, name, status) values (?, ?, ?)",
                  id,
                  profile.name(),
                  institution.status().name());
          db.jdbc()
              .batchUpdate(
                  "insert into ten.institution_module (tenant_id, code, contracted, enabled)"
                      + " values (?, ?, ?, ?)",
                  modules.stream()
                      .map(
                          module ->
                              new Object[] {
                                id, module.code(), module.contracted(), module.enabled()
                              })
                      .toList());
          return Boolean.TRUE;
        });
  }

  @Override
  public Optional<Institution> find(UUID institutionId) {
    return inInstitution(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select tenant_id, name, amie, funding, regime, district, area, status"
                        + " from ten.institution where tenant_id = ?",
                    JdbcInstitutionStore::institution,
                    institutionId)
                .stream()
                .findFirst());
  }

  @Override
  public List<InstitutionModule> modules(UUID institutionId) {
    return inInstitution(
        institutionId,
        () ->
            db.jdbc()
                .query(
                    "select code, contracted, enabled from ten.institution_module"
                        + " where tenant_id = ? order by code",
                    (row, number) ->
                        new InstitutionModule(
                            row.getString("code"),
                            row.getBoolean("contracted"),
                            row.getBoolean("enabled")),
                    institutionId));
  }

  @Override
  public void correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at) {
    UUID id = corrected.id();
    UUID changeId = UUID.randomUUID();
    inInstitution(
        id,
        () -> {
          InstitutionProfile profile = corrected.profile();
          db.jdbc()
              .update(
                  "update ten.institution set name = ?, amie = ?, funding = ?, regime = ?,"
                      + " district = ?, area = ?, updated_at = ? where tenant_id = ?",
                  profile.name(),
                  profile.amie(),
                  name(profile.classification().funding()),
                  name(profile.classification().regime()),
                  profile.location().district(),
                  name(profile.location().area()),
                  Timestamp.from(at),
                  id);
          db.jdbc()
              .batchUpdate(
                  "insert into ten.institution_history (tenant_id, change_id, occurred_at,"
                      + " author_id, subject, field, old_value, new_value)"
                      + " values (?, ?, ?, ?, 'INSTITUTION', ?, ?, ?)",
                  changes.stream()
                      .map(
                          change ->
                              new Object[] {
                                id,
                                changeId,
                                Timestamp.from(at),
                                authorId,
                                change.field(),
                                change.before(),
                                change.after()
                              })
                      .toList());
          return Boolean.TRUE;
        });
  }

  /** Runs the operation as the institution, whoever asks: an API request or the startup sync. */
  private <T> T inInstitution(UUID institutionId, Supplier<T> operation) {
    return TenantScope.enTenant(institutionId, () -> db.run(institutionId, operation));
  }

  private static Institution institution(ResultSet row, int number) throws SQLException {
    return new Institution(
        row.getObject("tenant_id", UUID.class),
        new InstitutionProfile(
            row.getString("name"),
            row.getString("amie"),
            new Classification(
                parse(Funding.class, row.getString("funding")),
                parse(Regime.class, row.getString("regime"))),
            new Location(row.getString("district"), parse(Area.class, row.getString("area")))),
        InstitutionStatus.valueOf(row.getString("status")));
  }

  private static <E extends Enum<E>> @Nullable E parse(Class<E> type, @Nullable String value) {
    return value == null ? null : Enum.valueOf(type, value);
  }

  private static @Nullable String name(@Nullable Enum<?> value) {
    return value == null ? null : value.name();
  }
}
