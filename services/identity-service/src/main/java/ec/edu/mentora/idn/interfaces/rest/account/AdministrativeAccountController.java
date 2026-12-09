package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.CreateAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.interfaces.rest.api.AdministrativeAccountsApi;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAdministrativeAccountRequest;
import ec.edu.mentora.idn.interfaces.rest.model.LocalAccountResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter that creates the accounts that administer the system. */
@RestController
public class AdministrativeAccountController implements AdministrativeAccountsApi {
  private final CreateAdministratorUseCase administrators;

  public AdministrativeAccountController(CreateAdministratorUseCase administrators) {
    this.administrators = administrators;
  }

  @Override
  public ResponseEntity<LocalAccountResponse> createAdministrativeAccount(
      CreateAdministrativeAccountRequest request) {
    CreateLocalAccountResult result =
        administrators.execute(TenantContext.require(), request.getUsername());
    if (result.status() == CreateLocalAccountResult.Status.CONFLICT) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "The user name belongs to another account");
    }
    return LocalAccountAnswers.of(result);
  }
}
