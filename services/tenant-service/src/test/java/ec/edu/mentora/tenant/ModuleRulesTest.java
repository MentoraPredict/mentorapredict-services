package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleRules;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Reason;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModuleRulesTest {
  private final List<InstitutionModule> initial = ModuleCatalogue.initial();

  /** The modules with one replaced. */
  private static List<InstitutionModule> with(
      List<InstitutionModule> base, String code, boolean contracted, boolean enabled) {
    return base.stream()
        .map(m -> m.code().equals(code) ? new InstitutionModule(code, contracted, enabled) : m)
        .toList();
  }

  @Test
  void aCodeThatIsNotInTheCatalogueIsUnknown() {
    assertThat(ModuleRules.check(initial, null, "MOD-99", true).reason())
        .isEqualTo(Reason.UNKNOWN_MODULE);
  }

  @Test
  void askingForTheStateItAlreadyHasIsAllowed() {
    assertThat(ModuleRules.check(initial, null, "MOD-05", true).allowed()).isTrue();
    assertThat(ModuleRules.check(initial, null, "MOD-09", false).allowed()).isTrue();
  }

  @Test
  void aModuleThatIsNotContractedCannotBeTurnedOn() {
    List<InstitutionModule> modules = with(initial, "MOD-05", false, false);

    assertThat(ModuleRules.check(modules, Funding.FISCAL, "MOD-05", true).reason())
        .isEqualTo(Reason.NOT_CONTRACTED);
  }

  @Test
  void pensionsNeedAFundingThatChargesThemAndItMustBeRegistered() {
    assertThat(ModuleRules.check(initial, null, "MOD-09", true).reason())
        .isEqualTo(Reason.NOT_ALLOWED_FOR_FUNDING);
    assertThat(ModuleRules.check(initial, Funding.FISCAL, "MOD-09", true).reason())
        .isEqualTo(Reason.NOT_ALLOWED_FOR_FUNDING);
    assertThat(ModuleRules.check(initial, Funding.MUNICIPAL, "MOD-09", true).reason())
        .isEqualTo(Reason.NOT_ALLOWED_FOR_FUNDING);
    assertThat(ModuleRules.check(initial, Funding.PARTICULAR, "MOD-09", true).allowed()).isTrue();
    assertThat(ModuleRules.check(initial, Funding.FISCOMISIONAL, "MOD-09", true).allowed())
        .isTrue();
  }

  @Test
  void theFundingOnlyMattersForPensions() {
    List<InstitutionModule> modules = with(initial, "MOD-05", true, false);

    assertThat(ModuleRules.check(modules, null, "MOD-05", true).allowed()).isTrue();
  }

  @Test
  void aMandatoryModuleCannotBeTurnedOff() {
    for (String code : List.of("MOD-01", "MOD-03", "MOD-04", "MOD-14")) {
      assertThat(ModuleRules.check(initial, Funding.PARTICULAR, code, false).reason())
          .as(code)
          .isEqualTo(Reason.MANDATORY_MODULE);
    }
  }

  @Test
  void anOptionalModuleCanBeTurnedOff() {
    assertThat(ModuleRules.check(initial, null, "MOD-05", false).allowed()).isTrue();
  }

  @Test
  void aModuleNeedsItsDependenciesToBeOn() {
    List<InstitutionModule> modules =
        with(
            with(with(initial, "MOD-15", true, false), "MOD-01", true, false),
            "MOD-14",
            true,
            false);

    Verdict verdict = ModuleRules.check(modules, null, "MOD-15", true);

    assertThat(verdict.reason()).isEqualTo(Reason.MISSING_DEPENDENCY);
    assertThat(verdict.modules()).containsExactly("MOD-01", "MOD-14");
  }

  @Test
  void aModuleWithItsDependenciesOnCanBeTurnedOn() {
    List<InstitutionModule> modules = with(initial, "MOD-07", true, false);

    assertThat(ModuleRules.check(modules, null, "MOD-07", true).allowed()).isTrue();
  }

  @Test
  void theCatalogueSaysWhatEachModuleNeeds() {
    assertThat(ModuleCatalogue.requires("MOD-07")).containsExactly("MOD-04");
    assertThat(ModuleCatalogue.requires("MOD-15")).containsExactly("MOD-01", "MOD-03", "MOD-14");
    assertThat(ModuleCatalogue.requires("MOD-05")).isEmpty();
    assertThat(ModuleCatalogue.isMandatory("MOD-14")).isTrue();
    assertThat(ModuleCatalogue.isMandatory("MOD-05")).isFalse();
  }
}
