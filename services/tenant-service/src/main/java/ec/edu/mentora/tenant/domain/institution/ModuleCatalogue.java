package ec.edu.mentora.tenant.domain.institution;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The modules of the platform, which of them cannot be turned off and which ones need others. The
 * codes come from the demo of the web application; confirm them against RN-107 of DOC-REQ-04 before
 * the first institution that is not a test uses them.
 */
public final class ModuleCatalogue {
  /** Pensions: only for institutions that charge them. */
  public static final String PENSIONS = "MOD-09";

  private static final List<String> CODES =
      List.of(
          "MOD-01", "MOD-02", "MOD-03", "MOD-04", "MOD-05", "MOD-06", "MOD-07", "MOD-08", PENSIONS,
          "MOD-11", "MOD-14", "MOD-15");

  /** Institutional core, assessment, attendance and virtual classroom: always on. */
  private static final Set<String> MANDATORY = Set.of("MOD-01", "MOD-03", "MOD-04", "MOD-14");

  /** Modules that only work while others are on: early warning needs attendance. */
  private static final Map<String, List<String>> REQUIRES =
      Map.of(
          "MOD-07", List.of("MOD-04"),
          "MOD-15", List.of("MOD-01", "MOD-03", "MOD-14"));

  private ModuleCatalogue() {}

  /** Every module is contracted and on, except pensions, which is contracted and off. */
  public static List<InstitutionModule> initial() {
    return CODES.stream()
        .map(code -> new InstitutionModule(code, true, !PENSIONS.equals(code)))
        .toList();
  }

  /** Whether the module cannot be turned off. */
  public static boolean isMandatory(String code) {
    return MANDATORY.contains(code);
  }

  /** The modules that have to be on for this one to be on; empty when it needs none. */
  public static List<String> requires(String code) {
    return REQUIRES.getOrDefault(code, List.of());
  }

  /**
   * Tells whether the funding forbids a module that is on.
   *
   * @param modules the modules of the institution
   * @param funding the funding that would apply; null while it is not registered
   */
  public static boolean conflictsWithFunding(
      List<InstitutionModule> modules, @Nullable Funding funding) {
    return funding != null
        && !funding.allowsPensions()
        && modules.stream().anyMatch(m -> PENSIONS.equals(m.code()) && m.enabled());
  }
}
