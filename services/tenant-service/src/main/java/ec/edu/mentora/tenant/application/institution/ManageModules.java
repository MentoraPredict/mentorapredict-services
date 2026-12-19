package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.ModuleUseCase;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reads the modules of the institution and turns them on or off under the rules of the catalogue.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class ManageModules implements ModuleUseCase {
  private final InstitutionStorePort store;
  private final Clock clock;

  public ManageModules(InstitutionStorePort store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  @Override
  public ActiveModules active(UUID institutionId) {
    String name =
        store
            .find(institutionId)
            .orElseThrow(() -> new ServiceUnavailableException("The institution is not installed"))
            .profile()
            .name();
    List<String> active =
        store.modules(institutionId).stream()
            .filter(InstitutionModule::enabled)
            .map(InstitutionModule::code)
            .toList();
    return new ActiveModules(name, active);
  }

  @Override
  public List<InstitutionModule> listSettings(UUID institutionId) {
    List<InstitutionModule> modules = store.modules(institutionId);
    if (modules.isEmpty()) {
      throw new ServiceUnavailableException("The institution is not installed");
    }
    return modules;
  }

  @Override
  public SwitchResult switchModule(
      UUID institutionId, @Nullable UUID authorId, String code, boolean enabled) {
    Verdict verdict =
        store.switchModule(
            institutionId, new ModuleChange(code, enabled, authorId, clock.instant()));
    if (!verdict.allowed()) {
      return new SwitchResult(verdict, null);
    }
    InstitutionModule module =
        store.modules(institutionId).stream()
            .filter(found -> found.code().equals(code))
            .findFirst()
            .orElseThrow(() -> new ServiceUnavailableException("The module disappeared"));
    return new SwitchResult(verdict, module);
  }
}
