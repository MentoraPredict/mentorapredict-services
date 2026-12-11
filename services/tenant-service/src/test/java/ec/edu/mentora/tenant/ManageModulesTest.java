package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.institution.ManageModules;
import ec.edu.mentora.tenant.application.port.in.ModuleUseCase.ActiveModules;
import ec.edu.mentora.tenant.application.port.in.ModuleUseCase.SwitchResult;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Reason;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageModulesTest {
  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  private final UUID id = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final FakeInstitutionStore store = new FakeInstitutionStore();
  private final ManageModules modules = new ManageModules(store, Clock.fixed(NOW, ZoneOffset.UTC));

  private void install(Funding funding) {
    store.install(
        new Institution(
            id,
            new InstitutionProfile(
                "Colegio", null, new Classification(funding, null), new Location(null, null)),
            InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  @Test
  void theActiveModulesAreTheOnesThatAreOn() {
    install(null);

    ActiveModules active = modules.active(id);

    assertThat(active.institutionName()).isEqualTo("Colegio");
    assertThat(active.activeModules()).contains("MOD-01", "MOD-05").doesNotContain("MOD-09");
  }

  @Test
  void onlyTheModulesThatAreOnAreActive() {
    install(null);
    store.setModules(
        List.of(
            new InstitutionModule("MOD-01", true, true),
            new InstitutionModule("MOD-02", true, false),
            new InstitutionModule("MOD-05", false, false)));

    assertThat(modules.active(id).activeModules()).containsExactly("MOD-01");
  }

  @Test
  void theSettingsListEveryModule() {
    install(null);

    assertThat(modules.listSettings(id)).hasSameSizeAs(ModuleCatalogue.initial());
  }

  @Test
  void withoutAnInstitutionNothingIsAvailable() {
    assertThatThrownBy(() -> modules.active(id)).isInstanceOf(ServiceUnavailableException.class);
    assertThatThrownBy(() -> modules.listSettings(id))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void turningAModuleOffSavesItWithItsAuthorAndTheEvent() {
    install(null);

    SwitchResult result = modules.switchModule(id, author, "MOD-05", false);

    assertThat(result.verdict().allowed()).isTrue();
    assertThat(result.module()).isEqualTo(new InstitutionModule("MOD-05", true, false));
    assertThat(store.history())
        .containsExactly(
            new FakeInstitutionStore.Entry(id, author, new FieldChange("MOD-05", "true", "false")));
    assertThat(store.switched())
        .extracting(ModuleSwitched::code, ModuleSwitched::enabled, ModuleSwitched::occurredAt)
        .containsExactly(tuple("MOD-05", false, NOW));
  }

  @Test
  void pensionsAreTurnedOnOnlyWithAFundingThatChargesThem() {
    install(Funding.FISCAL);

    SwitchResult result = modules.switchModule(id, author, "MOD-09", true);

    assertThat(result.verdict().reason()).isEqualTo(Reason.NOT_ALLOWED_FOR_FUNDING);
    assertThat(result.module()).isNull();
    assertThat(store.switched()).isEmpty();
  }

  @Test
  void pensionsAreTurnedOnForAParticularInstitution() {
    install(Funding.PARTICULAR);

    SwitchResult result = modules.switchModule(id, author, "MOD-09", true);

    assertThat(result.module()).isEqualTo(new InstitutionModule("MOD-09", true, true));
    assertThat(modules.active(id).activeModules()).contains("MOD-09");
  }

  @Test
  void aRejectedChangeLeavesNoHistoryNorEvent() {
    install(null);

    SwitchResult result = modules.switchModule(id, author, "MOD-01", false);

    assertThat(result.verdict().reason()).isEqualTo(Reason.MANDATORY_MODULE);
    assertThat(store.history()).isEmpty();
    assertThat(store.switched()).isEmpty();
  }

  @Test
  void askingForTheStateThatAModuleHasChangesNothing() {
    install(null);

    SwitchResult result = modules.switchModule(id, author, "MOD-05", true);

    assertThat(result.module()).isEqualTo(new InstitutionModule("MOD-05", true, true));
    assertThat(store.history()).isEmpty();
    assertThat(store.switched()).isEmpty();
  }

  @Test
  void aModuleThatDoesNotExistIsUnknown() {
    install(null);

    assertThat(modules.switchModule(id, author, "MOD-99", true).verdict().reason())
        .isEqualTo(Reason.UNKNOWN_MODULE);
  }
}
