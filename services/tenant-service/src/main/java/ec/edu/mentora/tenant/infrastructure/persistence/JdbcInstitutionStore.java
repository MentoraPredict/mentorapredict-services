package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.CorrectionVerdict;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import ec.edu.mentora.tenant.domain.institution.ModuleRules;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.institution.Regime;
import ec.edu.mentora.tenant.domain.institution.SchoolCalendar;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriodsRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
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
                  "insert into ten.institution (tenant_id, name, funding, status)"
                      + " values (?, ?, ?, ?)",
                  id,
                  profile.name(),
                  name(profile.classification().funding()),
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
          insertInitialParameters(id);
          return Boolean.TRUE;
        });
  }

  /** Every parameter starts with its initial value, from the origin. */
  private void insertInitialParameters(UUID id) {
    for (ParameterCode code : ParameterCode.values()) {
      ParameterRows.insert(
          db,
          id,
          new ParameterVersion(
              code,
              ParameterCatalogue.initial(code),
              ParameterCatalogue.ORIGIN,
              null,
              Instant.now(),
              null));
    }
  }

  @Override
  public Optional<Institution> find(UUID institutionId) {
    return inInstitution(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select tenant_id, name, amie, funding, regime, education_model, offer_type,"
                        + " district, area, status, registered_at"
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
  public CorrectionVerdict correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at) {
    UUID id = corrected.id();
    return inInstitution(
        id,
        () -> {
          // Same order as switchModule (the institution, then its modules), so two requests wait
          // for each other instead of blocking each other.
          lockInstitution(id);
          Classification classification = corrected.profile().classification();
          List<InstitutionModule> modules = lockedModules(id);
          if (ModuleCatalogue.conflictsWithFunding(modules, classification.funding())) {
            return CorrectionVerdict.FUNDING_CONFLICTS_WITH_MODULE;
          }
          if (GradingPeriodsRules.contradicts(
              classification,
              ParameterRows.read(db, id, ParameterCode.GRADING_PERIODS),
              SchoolCalendar.dayOf(at))) {
            return CorrectionVerdict.CLASSIFICATION_CONFLICTS_WITH_PERIODS;
          }
          updateProfile(corrected, at);
          recordChanges(id, changes, authorId, at);
          return corrected.profile().complete() && register(corrected, modules, at)
              ? CorrectionVerdict.SAVED_AND_REGISTERED
              : CorrectionVerdict.SAVED;
        });
  }

  /**
   * Marks the registration and writes its event, unless the institution was registered before. The
   * update only touches a row that has no mark yet and the row is locked, so two corrections that
   * complete the data at the same time register it once.
   *
   * @return whether this call registered the institution
   */
  private boolean register(Institution corrected, List<InstitutionModule> modules, Instant at) {
    UUID id = corrected.id();
    int marked =
        db.jdbc()
            .update(
                "update ten.institution set registered_at = ?"
                    + " where tenant_id = ? and registered_at is null",
                Timestamp.from(at),
                id);
    if (marked == 0) {
      return false;
    }
    InstitutionProfile profile = corrected.profile();
    String amie = Objects.requireNonNull(profile.amie());
    List<String> contracted =
        modules.stream()
            .filter(InstitutionModule::contracted)
            .map(InstitutionModule::code)
            .toList();
    InstitutionRegistered event =
        new InstitutionRegistered(
            UUID.randomUUID(), amie, profile.name(), contracted, SchoolCalendar.dayOf(at), at);
    db.jdbc()
        .update(
            "insert into ten.event_outbox (tenant_id, event_id, event_type, payload, occurred_at)"
                + " values (?, ?, ?, ?::jsonb, ?)",
            id,
            event.eventId(),
            RegistrationPayload.TYPE,
            RegistrationPayload.of(event).write(),
            Timestamp.from(at));
    return true;
  }

  private void updateProfile(Institution corrected, Instant at) {
    InstitutionProfile profile = corrected.profile();
    db.jdbc()
        .update(
            "update ten.institution set name = ?, amie = ?, funding = ?, regime = ?,"
                + " education_model = ?, offer_type = ?, district = ?, area = ?, updated_at = ?"
                + " where tenant_id = ?",
            profile.name(),
            profile.amie(),
            name(profile.classification().funding()),
            name(profile.classification().regime()),
            name(profile.classification().educationModel()),
            name(profile.classification().offerType()),
            profile.location().district(),
            name(profile.location().area()),
            Timestamp.from(at),
            corrected.id());
  }

  private void recordChanges(
      UUID id, List<FieldChange> changes, @Nullable UUID authorId, Instant at) {
    UUID changeId = UUID.randomUUID();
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
  }

  /** Waits for any other change of the institution to end and keeps it from starting another. */
  private void lockInstitution(UUID institutionId) {
    db.jdbc()
        .query(
            "select tenant_id from ten.institution where tenant_id = ? for update",
            (row, number) -> row.getObject(1, UUID.class),
            institutionId);
  }

  @Override
  public Verdict switchModule(UUID institutionId, ModuleChange change) {
    return inInstitution(
        institutionId,
        () -> {
          // The funding and the modules stay locked until the end, so a correction of the funding
          // and a change of modules of two requests cannot break a rule together.
          Funding funding = lockedFunding(institutionId);
          List<InstitutionModule> modules = lockedModules(institutionId);
          Verdict verdict = ModuleRules.check(modules, funding, change.code(), change.enabled());
          if (verdict.allowed() && differs(modules, change.code(), change.enabled())) {
            saveSwitch(institutionId, change);
          }
          return verdict;
        });
  }

  private @Nullable Funding lockedFunding(UUID institutionId) {
    // An empty text stands for a funding that is not registered: a list of rows cannot hold a null
    // without the nullness checks complaining.
    List<String> names =
        db.jdbc()
            .query(
                "select coalesce(funding, '') from ten.institution where tenant_id = ? for share",
                (row, number) -> row.getString(1),
                institutionId);
    String name = names.isEmpty() ? "" : names.getFirst();
    return name.isEmpty() ? null : Enum.valueOf(Funding.class, name);
  }

  private List<InstitutionModule> lockedModules(UUID institutionId) {
    return db.jdbc()
        .query(
            "select code, contracted, enabled from ten.institution_module"
                + " where tenant_id = ? order by code for update",
            (row, number) ->
                new InstitutionModule(
                    row.getString("code"), row.getBoolean("contracted"), row.getBoolean("enabled")),
            institutionId);
  }

  private static boolean differs(List<InstitutionModule> modules, String code, boolean enabled) {
    return modules.stream().anyMatch(m -> m.code().equals(code) && m.enabled() != enabled);
  }

  /** The new state, what it replaced and the event, in the transaction of the caller. */
  private void saveSwitch(UUID institutionId, ModuleChange change) {
    db.jdbc()
        .update(
            "update ten.institution_module set enabled = ? where tenant_id = ? and code = ?",
            change.enabled(),
            institutionId,
            change.code());
    db.jdbc()
        .update(
            "insert into ten.institution_history (tenant_id, change_id, occurred_at, author_id,"
                + " subject, field, old_value, new_value) values (?, ?, ?, ?, 'MODULE', ?, ?, ?)",
            institutionId,
            UUID.randomUUID(),
            Timestamp.from(change.at()),
            change.authorId(),
            change.code(),
            String.valueOf(!change.enabled()),
            String.valueOf(change.enabled()));
    db.jdbc()
        .update(
            "insert into ten.event_outbox (tenant_id, event_id, event_type, module_code, enabled,"
                + " occurred_at) values (?, ?, 'MODULE_SWITCHED', ?, ?, ?)",
            institutionId,
            UUID.randomUUID(),
            change.code(),
            change.enabled(),
            Timestamp.from(change.at()));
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
                parse(Regime.class, row.getString("regime")),
                parse(EducationModel.class, row.getString("education_model")),
                parse(OfferType.class, row.getString("offer_type"))),
            new Location(row.getString("district"), parse(Area.class, row.getString("area")))),
        InstitutionStatus.valueOf(row.getString("status")),
        instant(row.getTimestamp("registered_at")));
  }

  private static @Nullable Instant instant(@Nullable Timestamp value) {
    return value == null ? null : value.toInstant();
  }

  static <E extends Enum<E>> @Nullable E parse(Class<E> type, @Nullable String value) {
    return value == null ? null : Enum.valueOf(type, value);
  }

  private static @Nullable String name(@Nullable Enum<?> value) {
    return value == null ? null : value.name();
  }
}
