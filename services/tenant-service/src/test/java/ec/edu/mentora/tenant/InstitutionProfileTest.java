package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.Regime;
import java.util.List;
import org.junit.jupiter.api.Test;

class InstitutionProfileTest {
  private static final Classification NO_CLASSIFICATION = new Classification(null, null);
  private static final Location NO_LOCATION = new Location(null, null);

  @Test
  void aNewInstitutionHasOnlyANameAndIsAPublicSchool() {
    InstitutionProfile profile = InstitutionProfile.named("  Colegio Central ");

    assertThat(profile.name()).isEqualTo("Colegio Central");
    assertThat(profile.amie()).isNull();
    assertThat(profile.classification()).isEqualTo(new Classification(Funding.FISCAL, null));
    assertThat(profile.location()).isEqualTo(NO_LOCATION);
  }

  @Test
  void theDataIsCompleteWhenTheAmieTheClassificationAndTheLocationAreWritten() {
    InstitutionProfile whole =
        new InstitutionProfile(
            "Colegio",
            "17H00001",
            new Classification(Funding.FISCAL, Regime.COSTA_GALAPAGOS),
            new Location("D09", Area.RURAL));

    assertThat(whole.complete()).isTrue();
    assertThat(InstitutionProfile.named("Colegio").complete()).isFalse();
    assertThat(
            whole
                .correctedWith(
                    new Correction(null, null, NO_CLASSIFICATION, new Location(null, null)))
                .complete())
        .isTrue();
  }

  @Test
  void anyMissingFieldMakesTheDataIncomplete() {
    Classification classification = new Classification(Funding.FISCAL, Regime.COSTA_GALAPAGOS);
    Location location = new Location("D09", Area.RURAL);

    assertThat(new InstitutionProfile("C", null, classification, location).complete()).isFalse();
    assertThat(
            new InstitutionProfile(
                    "C", "17H00001", new Classification(Funding.FISCAL, null), location)
                .complete())
        .isFalse();
    assertThat(
            new InstitutionProfile(
                    "C", "17H00001", new Classification(null, Regime.COSTA_GALAPAGOS), location)
                .complete())
        .isFalse();
    assertThat(
            new InstitutionProfile("C", "17H00001", classification, new Location(null, Area.RURAL))
                .complete())
        .isFalse();
    assertThat(
            new InstitutionProfile("C", "17H00001", classification, new Location("D09", null))
                .complete())
        .isFalse();
  }

  @Test
  void refusesABlankNameAndTooLongTexts() {
    assertThatThrownBy(() -> InstitutionProfile.named("  "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> InstitutionProfile.named("x".repeat(201)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new InstitutionProfile("A", "9".repeat(21), NO_CLASSIFICATION, NO_LOCATION))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Location("d".repeat(41), null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aCorrectionChangesOnlyTheFieldsItCarries() {
    InstitutionProfile before =
        new InstitutionProfile(
            "Colegio", "17H00001", new Classification(Funding.FISCAL, null), NO_LOCATION);

    InstitutionProfile after =
        before.correctedWith(
            new Correction(null, null, NO_CLASSIFICATION, new Location("D17", Area.URBANA)));

    assertThat(after.name()).isEqualTo("Colegio");
    assertThat(after.amie()).isEqualTo("17H00001");
    assertThat(after.classification().funding()).isEqualTo(Funding.FISCAL);
    assertThat(after.location()).isEqualTo(new Location("D17", Area.URBANA));
  }

  @Test
  void listsEachFieldThatChangedWithItsPreviousValue() {
    InstitutionProfile before =
        new InstitutionProfile(
            "Colegio", null, new Classification(Funding.FISCAL, null), NO_LOCATION);
    InstitutionProfile after =
        before.correctedWith(
            new Correction(
                "Colegio Nuevo",
                "17H00001",
                new Classification(Funding.PARTICULAR, null),
                NO_LOCATION));

    assertThat(before.changesTo(after))
        .containsExactly(
            new FieldChange("name", "Colegio", "Colegio Nuevo"),
            new FieldChange("amie", null, "17H00001"),
            new FieldChange("funding", "FISCAL", "PARTICULAR"));
    assertThat(before.changesTo(before)).isEmpty();
  }

  @Test
  void everyModuleStartsContractedAndOnExceptPensions() {
    List<InstitutionModule> modules = ModuleCatalogue.initial();

    assertThat(modules).allMatch(InstitutionModule::contracted);
    assertThat(modules)
        .filteredOn(module -> !module.enabled())
        .extracting(InstitutionModule::code)
        .containsExactly(ModuleCatalogue.PENSIONS);
  }

  @Test
  void onlyFiscomisionalAndParticularInstitutionsMayHavePensionsOn() {
    List<InstitutionModule> withPensions =
        List.of(new InstitutionModule(ModuleCatalogue.PENSIONS, true, true));

    assertThat(ModuleCatalogue.conflictsWithFunding(withPensions, Funding.FISCAL)).isTrue();
    assertThat(ModuleCatalogue.conflictsWithFunding(withPensions, Funding.MUNICIPAL)).isTrue();
    assertThat(ModuleCatalogue.conflictsWithFunding(withPensions, Funding.PARTICULAR)).isFalse();
    assertThat(ModuleCatalogue.conflictsWithFunding(withPensions, Funding.FISCOMISIONAL)).isFalse();
    assertThat(ModuleCatalogue.conflictsWithFunding(ModuleCatalogue.initial(), Funding.FISCAL))
        .isFalse();
  }
}
