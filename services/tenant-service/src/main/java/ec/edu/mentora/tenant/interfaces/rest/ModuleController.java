package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.port.in.ModuleUseCase;
import ec.edu.mentora.tenant.application.port.in.ModuleUseCase.ActiveModules;
import ec.edu.mentora.tenant.application.port.in.ModuleUseCase.SwitchResult;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Reason;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import ec.edu.mentora.tenant.interfaces.rest.api.ModulesApi;
import ec.edu.mentora.tenant.interfaces.rest.model.InstalledModules;
import ec.edu.mentora.tenant.interfaces.rest.model.ModuleSetting;
import ec.edu.mentora.tenant.interfaces.rest.model.ModuleSettingList;
import ec.edu.mentora.tenant.interfaces.rest.model.ModuleSwitchRequest;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the modules of the institution of the installation. */
@RestController
public class ModuleController implements ModulesApi {

  private final ModuleUseCase modules;

  public ModuleController(ModuleUseCase modules) {
    this.modules = modules;
  }

  @Override
  public ResponseEntity<InstalledModules> readInstalledModules() {
    ActiveModules active = modules.active(TenantContext.require());
    return ResponseEntity.ok(
        new InstalledModules(active.institutionName(), active.activeModules()));
  }

  @Override
  public ResponseEntity<ModuleSettingList> listModuleSettings() {
    return ResponseEntity.ok(
        new ModuleSettingList(
            modules.listSettings(TenantContext.require()).stream()
                .map(ModuleController::setting)
                .toList()));
  }

  @Override
  public ResponseEntity<ModuleSetting> switchModule(String code, ModuleSwitchRequest request) {
    SwitchResult result =
        modules.switchModule(
            TenantContext.require(),
            SignedInUser.id(),
            code,
            Objects.requireNonNull(request.getEnabled()));
    Verdict verdict = result.verdict();
    return switch (verdict.reason()) {
      case ALLOWED -> ResponseEntity.ok(setting(Objects.requireNonNull(result.module())));
      case UNKNOWN_MODULE ->
          throw new ErrorResponseException(
              HttpStatus.NOT_FOUND,
              ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "There is no such module"),
              null);
      case NOT_CONTRACTED -> throw rejection(HttpStatus.FORBIDDEN, verdict);
      case MANDATORY_MODULE, MISSING_DEPENDENCY, NOT_ALLOWED_FOR_FUNDING ->
          throw rejection(HttpStatus.CONFLICT, verdict);
    };
  }

  private static ModuleSetting setting(InstitutionModule module) {
    return new ModuleSetting(
        module.code(),
        module.contracted(),
        module.enabled(),
        ModuleCatalogue.isMandatory(module.code()),
        ModuleCatalogue.requires(module.code()));
  }

  /** The answer names the reason and the modules that explain it; see {@link ApiErrors}. */
  private static RuleRejection rejection(HttpStatus status, Verdict verdict) {
    Reason reason = verdict.reason();
    return new RuleRejection(status, reason.name(), detail(reason), verdict.modules());
  }

  private static String detail(Reason reason) {
    return switch (reason) {
      case NOT_CONTRACTED -> "The institution did not contract the module";
      case MANDATORY_MODULE -> "The module cannot be turned off";
      case MISSING_DEPENDENCY -> "The module needs other modules that are off";
      case NOT_ALLOWED_FOR_FUNDING -> "The funding does not allow the module";
      case ALLOWED, UNKNOWN_MODULE -> reason.name();
    };
  }
}
