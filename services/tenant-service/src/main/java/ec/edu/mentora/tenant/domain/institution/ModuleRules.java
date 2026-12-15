package ec.edu.mentora.tenant.domain.institution;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** What decides whether a module may be turned on or off. */
public final class ModuleRules {

  /** Why a module can or cannot change. */
  public enum Reason {
    /** The change is allowed, or the module already is as asked. */
    ALLOWED,
    /** The code is not a module of the platform. */
    UNKNOWN_MODULE,
    /** The institution did not contract the module, so it cannot be turned on. */
    NOT_CONTRACTED,
    /** The module cannot be turned off. */
    MANDATORY_MODULE,
    /** Turning it on needs other modules that are off; they are in the verdict. */
    MISSING_DEPENDENCY,
    /** Pensions need a funding that charges them, and it has to be registered. */
    NOT_ALLOWED_FOR_FUNDING
  }

  /**
   * The answer of the rules.
   *
   * @param reason whether the change is allowed or why not
   * @param modules the modules that are off and that {@code MISSING_DEPENDENCY} needs; empty
   *     otherwise
   */
  public record Verdict(Reason reason, List<String> modules) {

    /** Keeps its own copy of the modules, so nobody can change them afterwards. */
    public Verdict {
      modules = List.copyOf(modules);
    }

    /** Whether the change may be applied. */
    public boolean allowed() {
      return reason == Reason.ALLOWED;
    }

    static Verdict of(Reason reason) {
      return new Verdict(reason, List.of());
    }
  }

  private ModuleRules() {}

  /**
   * Decides whether a module can be turned on or off. Asking for the state it already has is always
   * allowed and changes nothing.
   *
   * @param modules the modules of the institution as they are now
   * @param funding the funding of the institution; null while it is not registered
   * @param code the module to change
   * @param enable true to turn it on, false to turn it off
   */
  public static Verdict check(
      List<InstitutionModule> modules, @Nullable Funding funding, String code, boolean enable) {
    Optional<InstitutionModule> found =
        modules.stream().filter(module -> module.code().equals(code)).findFirst();
    if (found.isEmpty()) {
      return Verdict.of(Reason.UNKNOWN_MODULE);
    }
    InstitutionModule current = found.get();
    if (current.enabled() == enable) {
      return Verdict.of(Reason.ALLOWED);
    }
    return enable ? canTurnOn(modules, funding, current) : canTurnOff(code);
  }

  private static Verdict canTurnOn(
      List<InstitutionModule> modules, @Nullable Funding funding, InstitutionModule module) {
    if (!module.contracted()) {
      return Verdict.of(Reason.NOT_CONTRACTED);
    }
    if (ModuleCatalogue.PENSIONS.equals(module.code())
        && (funding == null || !funding.allowsPensions())) {
      return Verdict.of(Reason.NOT_ALLOWED_FOR_FUNDING);
    }
    List<String> missing =
        ModuleCatalogue.requires(module.code()).stream()
            .filter(required -> !isOn(modules, required))
            .toList();
    return missing.isEmpty()
        ? Verdict.of(Reason.ALLOWED)
        : new Verdict(Reason.MISSING_DEPENDENCY, missing);
  }

  /**
   * Every module that another one needs is mandatory, so a module that can be turned off has nobody
   * depending on it. If the catalogue ever has a module that is needed and optional, the rule that
   * stops turning it off while others use it belongs here.
   */
  private static Verdict canTurnOff(String code) {
    return ModuleCatalogue.isMandatory(code)
        ? Verdict.of(Reason.MANDATORY_MODULE)
        : Verdict.of(Reason.ALLOWED);
  }

  private static boolean isOn(List<InstitutionModule> modules, String code) {
    return modules.stream().anyMatch(module -> module.code().equals(code) && module.enabled());
  }
}
