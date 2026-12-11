package ec.edu.mentora.tenant.application.port.in;

import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads the modules of the institution and turns them on or off. */
public interface ModuleUseCase {

  /**
   * The name of the institution and its modules that are on, for any signed-in user.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException while it is not installed
   */
  ActiveModules active(UUID institutionId);

  /**
   * Every module with whether it is contracted and on.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException while it is not installed
   */
  List<InstitutionModule> listSettings(UUID institutionId);

  /**
   * Turns a module on or off if the rules allow it, recording who did it and publishing the event.
   * Asking for the state the module already has changes nothing and publishes nothing.
   *
   * @param institutionId the institution of the token
   * @param authorId who asked for it, or null when the token does not identify a person
   * @param code the module
   * @param enabled true to turn it on, false to turn it off
   */
  SwitchResult switchModule(
      UUID institutionId, @Nullable UUID authorId, String code, boolean enabled);

  /**
   * What a signed-in user sees of the installation.
   *
   * @param institutionName name of the institution
   * @param activeModules codes of the modules that are on, in order
   */
  record ActiveModules(String institutionName, List<String> activeModules) {
    /** Keeps its own copy of the codes, so nobody can change them afterwards. */
    public ActiveModules {
      activeModules = List.copyOf(activeModules);
    }
  }

  /**
   * What happened to a request to turn a module on or off.
   *
   * @param verdict whether it was applied or why not
   * @param module the module as it is now; null when it was not applied
   */
  record SwitchResult(Verdict verdict, @Nullable InstitutionModule module) {}
}
