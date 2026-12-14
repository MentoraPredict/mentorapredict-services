package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.domain.institution.CorrectionVerdict;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ParameterChanged;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import ec.edu.mentora.tenant.domain.parameter.Archival;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Reason;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** The versions of the parameters against a real PostgreSQL, with the restricted role. */
class JdbcParameterStoreIT {
  private static final TenantDatabase DATABASE = new TenantDatabase();
  private static final UUID ID = UUID.randomUUID();
  private static final UUID OTHER = UUID.randomUUID();
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);
  private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");
  private static JdbcInstitutionStore institutions;
  private static JdbcParameterStore parameters;

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
    institutions = new JdbcInstitutionStore(DATABASE.application());
    parameters = new JdbcParameterStore(DATABASE.application());
    install(ID);
    classify(ID, Funding.PARTICULAR, null);
    addInstitution(OTHER);
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  /** The installation has one institution: another one is only written, as its owner would. */
  private static void addInstitution(UUID id) {
    addInstitution(id, 3);
  }

  /** Like {@link #addInstitution(UUID)}, with another number of periods in force. */
  private static void addInstitution(UUID id, int periods) {
    InstitutionJdbc owner = DATABASE.owner();
    TenantContext.set(id);
    try {
      owner.run(
          id,
          () -> {
            owner
                .jdbc()
                .update(
                    "insert into ten.institution (tenant_id, name, funding, status)"
                        + " values (?, 'Otro colegio', 'PARTICULAR', 'ACTIVE')",
                    id);
            return owner
                .jdbc()
                .update(
                    "insert into ten.parameter_version (tenant_id, code, valid_from, value)"
                        + " values (?, 'GRADING_PERIODS', date '2000-01-01',"
                        + " ?::jsonb)",
                    id,
                    "{\"count\": %d, \"type\": \"OTRO\"}".formatted(periods));
          });
    } finally {
      TenantContext.clear();
    }
  }

  /** Corrects the funding and the model, as the administrator would. */
  private static CorrectionVerdict classify(
      UUID id, Funding funding, @Nullable EducationModel model) {
    Institution current = institutions.find(id).orElseThrow();
    InstitutionProfile next =
        current
            .profile()
            .correctedWith(
                new Correction(
                    null,
                    null,
                    new Classification(funding, null, model, null),
                    new Location(null, null)));
    return institutions.correct(
        current.withProfile(next), current.profile().changesTo(next), null, AT);
  }

  private static void install(UUID id) {
    institutions.install(
        new Institution(id, InstitutionProfile.named("Colegio"), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  private static ParameterVersion version(LocalDate from, int count, UUID author, String document) {
    return new ParameterVersion(
        ParameterCode.GRADING_PERIODS,
        new GradingPeriods(count, PeriodType.QUIMESTRAL),
        from,
        author,
        AT,
        document);
  }

  private static ParameterHistory history(UUID id) {
    return parameters.history(id, ParameterCode.GRADING_PERIODS);
  }

  @Test
  void installingTheInstitutionWritesTheInitialValueFromTheOrigin() {
    ParameterVersion initial = history(ID).all().getFirst().version();

    assertThat(initial.validFrom()).isEqualTo(ParameterCatalogue.ORIGIN);
    assertThat(initial.value()).isEqualTo(new GradingPeriods(3, PeriodType.TRIMESTRAL));
    assertThat(initial.authorId()).isNull();
    assertThat(initial.supportingDocument()).isNull();
  }

  @Test
  void aVersionIsSavedWithItsAuthorAndDocumentAndTheOldOneIsKept() {
    UUID author = UUID.randomUUID();
    LocalDate from = TODAY.plusMonths(8);

    assertThat(parameters.save(ID, version(from, 2, author, "Resolución 12"), TODAY).allowed())
        .isTrue();

    var all = history(ID).all();
    assertThat(all).hasSize(2);
    assertThat(all.getFirst().validUntil()).isEqualTo(from.minusDays(1));
    ParameterVersion saved = all.getLast().version();
    assertThat(saved.value()).isEqualTo(new GradingPeriods(2, PeriodType.QUIMESTRAL));
    assertThat(saved.authorId()).isEqualTo(author);
    assertThat(saved.supportingDocument()).isEqualTo("Resolución 12");
    assertThat(saved.createdAt()).isEqualTo(AT);
    assertThat(history(ID).at(TODAY).orElseThrow().version().value())
        .isEqualTo(new GradingPeriods(3, PeriodType.TRIMESTRAL));
  }

  @Test
  void theRulesAreCheckedInsideTheTransactionAndARefusedVersionIsNotSaved() {
    UUID id = UUID.randomUUID();
    addInstitution(id);
    LocalDate from = TODAY.plusDays(40);
    assertThat(parameters.save(id, version(from, 2, UUID.randomUUID(), null), TODAY).allowed())
        .isTrue();

    assertThat(parameters.save(id, version(from, 4, UUID.randomUUID(), null), TODAY).reason())
        .isEqualTo(Reason.VALID_FROM_NOT_AFTER_LATEST);
    assertThat(
            parameters
                .save(id, version(TODAY.minusDays(1), 4, UUID.randomUUID(), null), TODAY)
                .reason())
        .isEqualTo(Reason.VALID_FROM_IN_THE_PAST);

    assertThat(history(id).all()).hasSize(2);
  }

  @Test
  void addingAndArchivingAVersionWaitInTheOutboxWithBothValues() {
    UUID id = UUID.randomUUID();
    addInstitution(id);
    UUID author = UUID.randomUUID();
    LocalDate from = TODAY.plusDays(40);
    String initial = "{\"count\": 3, \"type\": \"OTRO\"}";
    String next = "{\"count\": 2, \"type\": \"QUIMESTRAL\"}";

    parameters.save(id, version(from, 2, author, null), TODAY);
    parameters.archive(id, ParameterCode.GRADING_PERIODS, from, archival(author));
    // A refused request announces nothing.
    parameters.save(id, version(TODAY.minusDays(1), 4, author, null), TODAY);

    JdbcEventOutbox outbox = new JdbcEventOutbox(DATABASE.application());
    List<TenantEvent> delivered = new ArrayList<>();
    while (outbox.deliverNext(id, delivered::add)) {
      assertThat(delivered).hasSizeLessThanOrEqualTo(2);
    }

    assertThat(delivered)
        .map(ParameterChanged.class::cast)
        .extracting(
            ParameterChanged::change,
            ParameterChanged::previousValue,
            ParameterChanged::newValue,
            ParameterChanged::actorId)
        .containsExactlyInAnyOrder(
            tuple(ParameterChanged.Change.VERSION_ADDED, initial, next, author),
            tuple(ParameterChanged.Change.VERSION_ARCHIVED, next, initial, author));
  }

  @Test
  void aVersionOfOneInstitutionIsNotSeenByAnother() {
    UUID id = UUID.randomUUID();
    addInstitution(id);
    parameters.save(id, version(TODAY.plusDays(5), 6, UUID.randomUUID(), null), TODAY);

    assertThat(history(id).all()).hasSize(2);
    assertThat(history(OTHER).all()).hasSize(1);
  }

  @Test
  void theApplicationCannotChangeOrRemoveAVersion() {
    InstitutionJdbc application = DATABASE.application();
    TenantContext.set(ID);
    try {
      assertThatThrownBy(
              () ->
                  application.run(
                      ID,
                      () ->
                          application
                              .jdbc()
                              .update("update ten.parameter_version set valid_from = valid_from")))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(
              () ->
                  application.run(
                      ID, () -> application.jdbc().update("delete from ten.parameter_version")))
          .isInstanceOf(DataAccessException.class);
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void theFundingOfTheInstitutionDecidesWhatPeriodsAreSaved() {
    UUID id = UUID.randomUUID();
    addInstitution(id);
    assertThat(classify(id, Funding.FISCAL, null)).isEqualTo(CorrectionVerdict.SAVED);

    assertThat(parameters.save(id, version(TODAY.plusDays(5), 2, null, null), TODAY).reason())
        .isEqualTo(Reason.PERIODS_MUST_BE_THREE);
    assertThat(parameters.save(id, version(TODAY.plusDays(5), 3, null, null), TODAY).allowed())
        .isTrue();
    assertThat(classify(id, Funding.FISCAL, EducationModel.INTERCULTURAL_BILINGUE))
        .isEqualTo(CorrectionVerdict.SAVED);
    assertThat(parameters.save(id, version(TODAY.plusDays(9), 2, null, null), TODAY).allowed())
        .isTrue();
    assertThat(history(id).all()).hasSize(3);
  }

  @Test
  void aVersionOfTodayIsRefusedForTheGradingPeriods() {
    assertThat(parameters.save(ID, version(TODAY, 4, null, null), TODAY).reason())
        .isEqualTo(Reason.VALID_FROM_NOT_AFTER_TODAY);
  }

  @Test
  void anOrdinaryPublicClassificationIsRefusedWhilePeriodsInForceAreNotThree() {
    UUID id = UUID.randomUUID();
    addInstitution(id, 4);

    assertThat(classify(id, Funding.FISCAL, null))
        .isEqualTo(CorrectionVerdict.CLASSIFICATION_CONFLICTS_WITH_PERIODS);
    assertThat(institutions.find(id).orElseThrow().profile().classification().funding())
        .isEqualTo(Funding.PARTICULAR);
    assertThat(classify(id, Funding.FISCAL, EducationModel.INTERCULTURAL_BILINGUE))
        .isEqualTo(CorrectionVerdict.SAVED);
  }

  @Test
  void aScheduledVersionDoesNotBlockTheClassification() {
    UUID id = UUID.randomUUID();
    addInstitution(id);
    assertThat(parameters.save(id, version(TODAY.plusDays(40), 4, null, null), TODAY).allowed())
        .isTrue();

    assertThat(classify(id, Funding.FISCAL, null)).isEqualTo(CorrectionVerdict.SAVED);
  }

  @Test
  void anArchivedVersionStopsCountingAndACorrectedOneStartsTheSameDay() {
    UUID id = UUID.randomUUID();
    UUID author = UUID.randomUUID();
    addInstitution(id);
    LocalDate from = TODAY.plusDays(40);
    parameters.save(id, version(from, 4, author, "Resolución equivocada"), TODAY);

    assertThat(
            parameters.archive(id, ParameterCode.GRADING_PERIODS, from, archival(author)).allowed())
        .isTrue();

    assertThat(history(id).all()).hasSize(1);
    assertThat(parameters.archived(id, ParameterCode.GRADING_PERIODS))
        .singleElement()
        .satisfies(
            archived -> {
              assertThat(archived.archivedBy()).isEqualTo(author);
              assertThat(archived.archivedAt()).isEqualTo(AT);
              assertThat(archived.version().validFrom()).isEqualTo(from);
              assertThat(archived.version().supportingDocument())
                  .isEqualTo("Resolución equivocada");
            });
    assertThat(parameters.save(id, version(from, 3, author, null), TODAY).allowed()).isTrue();
    assertThat(history(id).all()).hasSize(2);
    assertThat(history(id).all().getLast().version().value())
        .isEqualTo(new GradingPeriods(3, PeriodType.QUIMESTRAL));
  }

  @Test
  void aVersionThatAlreadyRulesOrDoesNotExistIsNotArchived() {
    assertThat(
            parameters
                .archive(
                    ID, ParameterCode.GRADING_PERIODS, ParameterCatalogue.ORIGIN, archival(null))
                .reason())
        .isEqualTo(Reason.VERSION_NOT_SCHEDULED);
    assertThat(
            parameters
                .archive(ID, ParameterCode.GRADING_PERIODS, TODAY.plusDays(3), archival(null))
                .reason())
        .isEqualTo(Reason.VERSION_NOT_FOUND);
    assertThat(parameters.archived(ID, ParameterCode.GRADING_PERIODS)).isEmpty();
  }

  @Test
  void anArchivalOfOneInstitutionIsNotSeenByAnother() {
    UUID id = UUID.randomUUID();
    addInstitution(id);
    parameters.save(id, version(TODAY.plusDays(5), 4, null, null), TODAY);
    parameters.archive(id, ParameterCode.GRADING_PERIODS, TODAY.plusDays(5), archival(null));

    assertThat(parameters.archived(id, ParameterCode.GRADING_PERIODS)).hasSize(1);
    assertThat(parameters.archived(OTHER, ParameterCode.GRADING_PERIODS)).isEmpty();
  }

  @Test
  void theApplicationCannotChangeOrRemoveAnArchival() {
    InstitutionJdbc application = DATABASE.application();
    TenantContext.set(ID);
    try {
      assertThatThrownBy(
              () ->
                  application.run(
                      ID,
                      () ->
                          application
                              .jdbc()
                              .update(
                                  "update ten.parameter_version_archive"
                                      + " set archived_at = archived_at")))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(
              () ->
                  application.run(
                      ID,
                      () -> application.jdbc().update("delete from ten.parameter_version_archive")))
          .isInstanceOf(DataAccessException.class);
    } finally {
      TenantContext.clear();
    }
  }

  private static Archival archival(@Nullable UUID author) {
    return new Archival(author, AT, TODAY);
  }
}
