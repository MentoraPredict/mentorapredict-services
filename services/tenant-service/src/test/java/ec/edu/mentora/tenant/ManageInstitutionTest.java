package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.institution.ManageInstitution;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase.CorrectionResult;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase.CorrectionResult.Outcome;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import java.time.Clock;
import java.time.Instant;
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

  @Test
  void aFundingThatForbidsAModuleThatIsOnIsRejectedAndNothingChanges() {
    store.setModules(List.of(new InstitutionModule(ModuleCatalogue.PENSIONS, true, true)));

    CorrectionResult result = institutions.correct(id, author, funding(Funding.FISCAL));

    assertThat(result.outcome()).isEqualTo(Outcome.FUNDING_CONFLICTS_WITH_MODULE);
    assertThat(result.institution()).isNull();
    assertThat(institutions.read(id).profile().classification().funding()).isNull();
    assertThat(store.history()).isEmpty();
  }

  @Test
  void aFundingThatAllowsPensionsIsAcceptedWhilePensionsAreOn() {
    store.setModules(List.of(new InstitutionModule(ModuleCatalogue.PENSIONS, true, true)));

    CorrectionResult result = institutions.correct(id, author, funding(Funding.PARTICULAR));

    assertThat(result.outcome()).isEqualTo(Outcome.CORRECTED);
  }
}
