package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.institution.ManageInstitution;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase.CorrectionResult;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase.CorrectionResult.Outcome;
import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.institution.Regime;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageInstitutionTest {
  private final UUID id = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final FakeInstitutionStore store = new FakeInstitutionStore();
  private final ManageInstitution institutions =
      new ManageInstitution(
          store, Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC));

  @BeforeEach
  void installTheInstitution() {
    store.install(
        new Institution(id, InstitutionProfile.named("Colegio"), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  private static Correction amie(String amie) {
    return new Correction(null, amie, new Classification(null, null), new Location(null, null));
  }

  private static Correction funding(Funding funding) {
    return new Correction(null, null, new Classification(funding, null), new Location(null, null));
  }

  @Test
  void anInstitutionThatIsNotInstalledIsUnavailable() {
    assertThatThrownBy(() -> institutions.read(UUID.randomUUID()))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void aCorrectionIsAppliedAndEachChangedFieldIsRecordedWithItsAuthor() {
    CorrectionResult result = institutions.correct(id, author, amie("17H00001"));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
    assertThat(institutions.read(id).profile().amie()).isEqualTo("17H00001");
    assertThat(store.history())
        .containsExactly(
            new FakeInstitutionStore.Entry(id, author, new FieldChange("amie", null, "17H00001")));
  }

  @Test
  void theAmieCanBeCorrectedAgain() {
    institutions.correct(id, author, amie("17H00001"));
    institutions.correct(id, null, amie("17H00002"));

    assertThat(institutions.read(id).profile().amie()).isEqualTo("17H00002");
    assertThat(store.history()).hasSize(2);
    assertThat(store.history().get(1).change())
        .isEqualTo(new FieldChange("amie", "17H00001", "17H00002"));
    assertThat(store.history().get(1).authorId()).isNull();
  }

  @Test
  void aCorrectionThatChangesNothingLeavesNoHistory() {
    institutions.correct(id, author, amie("17H00001"));
    institutions.correct(id, author, amie("17H00001"));

    assertThat(store.history()).hasSize(1);
  }

  /** Starts from a private school, since a new institution is a public one. */
  private void startAsPrivate() {
    store.install(
        new Institution(
            id,
            new InstitutionProfile(
                "Colegio",
                null,
                new Classification(Funding.PARTICULAR, null),
                new Location(null, null)),
            InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  @Test
  void aNewInstitutionIsAPublicSchoolUntilItsAdministratorChangesIt() {
    assertThat(institutions.read(id).profile().classification().funding())
        .isEqualTo(Funding.FISCAL);
  }

  @Test
  void aFundingThatForbidsAModuleThatIsOnIsRejectedAndNothingChanges() {
    startAsPrivate();
    store.setModules(List.of(new InstitutionModule(ModuleCatalogue.PENSIONS, true, true)));

    CorrectionResult result = institutions.correct(id, author, funding(Funding.FISCAL));

    assertThat(result.outcome()).isEqualTo(Outcome.FUNDING_CONFLICTS_WITH_MODULE);
    assertThat(result.institution()).isNull();
    assertThat(institutions.read(id).profile().classification().funding())
        .isEqualTo(Funding.PARTICULAR);
    assertThat(store.history()).isEmpty();
  }

  @Test
  void aFundingThatAllowsPensionsIsAcceptedWhilePensionsAreOn() {
    startAsPrivate();
    store.setModules(List.of(new InstitutionModule(ModuleCatalogue.PENSIONS, true, true)));

    CorrectionResult result = institutions.correct(id, author, funding(Funding.PARTICULAR));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
  }

  private static Correction classified(Funding funding, EducationModel model, OfferType offer) {
    return new Correction(
        null, null, new Classification(funding, null, model, offer), new Location(null, null));
  }

  private static ParameterHistory periods(int count) {
    return new ParameterHistory(
        ParameterCode.GRADING_PERIODS,
        List.of(
            new ParameterVersion(
                ParameterCode.GRADING_PERIODS,
                new GradingPeriods(count, PeriodType.OTRO),
                ParameterCatalogue.ORIGIN,
                null,
                Instant.EPOCH,
                null)));
  }

  @Test
  void theModelAndTheOfferAreCorrectedAndRecordedLikeAnyOtherField() {
    CorrectionResult result =
        institutions.correct(
            id,
            author,
            classified(null, EducationModel.INTERCULTURAL_BILINGUE, OfferType.EXTRAORDINARIA));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
    assertThat(store.history())
        .extracting(entry -> entry.change().field())
        .containsExactlyInAnyOrder("educationModel", "offerType");
  }

  @Test
  void anOrdinaryPublicClassificationIsRejectedWhilePeriodsAreNotThree() {
    startAsPrivate();
    store.setPeriods(periods(4));

    CorrectionResult result =
        institutions.correct(id, author, classified(Funding.FISCAL, null, null));

    assertThat(result.outcome()).isEqualTo(Outcome.CLASSIFICATION_CONFLICTS_WITH_PERIODS);
    assertThat(institutions.read(id).profile().classification().funding())
        .isEqualTo(Funding.PARTICULAR);
    assertThat(store.history()).isEmpty();
  }

  @Test
  void anOrdinaryPublicClassificationIsAcceptedWhilePeriodsAreThree() {
    startAsPrivate();
    store.setPeriods(periods(3));

    CorrectionResult result =
        institutions.correct(id, author, classified(Funding.FISCAL, null, null));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
  }

  @Test
  void aBilingualPublicSchoolMayKeepFourPeriods() {
    startAsPrivate();
    store.setPeriods(periods(4));

    CorrectionResult result =
        institutions.correct(
            id, author, classified(Funding.FISCAL, EducationModel.INTERCULTURAL_BILINGUE, null));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
  }

  @Test
  void aScheduledVersionDoesNotBlockTheClassificationBecauseItCanStillBeReplaced() {
    startAsPrivate();
    store.setPeriods(
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS,
            List.of(version(ParameterCatalogue.ORIGIN, 3), version(LocalDate.of(2027, 9, 1), 4))));

    CorrectionResult result =
        institutions.correct(id, author, classified(Funding.FISCAL, null, null));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
  }

  private static Correction complete() {
    return new Correction(
        null,
        "17H00001",
        new Classification(Funding.FISCAL, Regime.SIERRA_AMAZONIA),
        new Location("D17D01", Area.URBANA));
  }

  @Test
  void completingTheDataRegistersTheInstitutionAndKeepsOneEventForTheOutbox() {
    CorrectionResult result = institutions.correct(id, author, complete());

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
    assertThat(result.institution()).isNotNull();
    assertThat(result.institution().registeredAt())
        .isEqualTo(Instant.parse("2026-12-11T10:00:00Z"));
    assertThat(institutions.read(id).registeredAt())
        .isEqualTo(Instant.parse("2026-12-11T10:00:00Z"));
    assertThat(store.registered()).hasSize(1);
    InstitutionRegistered event = store.registered().getFirst();
    assertThat(event.amie()).isEqualTo("17H00001");
    assertThat(event.name()).isEqualTo("Colegio");
    assertThat(event.startDate()).isEqualTo(LocalDate.of(2026, 12, 11));
    assertThat(event.contractedModules())
        .containsExactlyElementsOf(
            ModuleCatalogue.initial().stream()
                .filter(InstitutionModule::contracted)
                .map(InstitutionModule::code)
                .toList());
  }

  @Test
  void whileSomeDataIsMissingTheInstitutionIsNotRegistered() {
    institutions.correct(id, author, amie("17H00001"));

    assertThat(institutions.read(id).registeredAt()).isNull();
    assertThat(store.registered()).isEmpty();
  }

  @Test
  void theRegistrationHappensOnlyOnce() {
    institutions.correct(id, author, complete());
    institutions.correct(id, author, amie("17H00002"));
    institutions.correct(id, author, funding(Funding.MUNICIPAL));

    assertThat(store.registered()).hasSize(1);
    assertThat(institutions.read(id).registeredAt()).isNotNull();
  }

  @Test
  void aCorrectionThatIsRejectedDoesNotRegisterTheInstitution() {
    store.setModules(List.of(new InstitutionModule(ModuleCatalogue.PENSIONS, true, true)));

    CorrectionResult result = institutions.correct(id, author, complete());

    assertThat(result.outcome()).isEqualTo(Outcome.FUNDING_CONFLICTS_WITH_MODULE);
    assertThat(store.registered()).isEmpty();
    assertThat(institutions.read(id).registeredAt()).isNull();
  }

  private static ParameterVersion version(LocalDate from, int count) {
    return new ParameterVersion(
        ParameterCode.GRADING_PERIODS,
        new GradingPeriods(count, PeriodType.OTRO),
        from,
        null,
        Instant.EPOCH,
        null);
  }
}
