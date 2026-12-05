package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountUseCase;
import ec.edu.mentora.idn.domain.account.PersonName;
import ec.edu.mentora.idn.interfaces.rest.api.LocalAccountsApi;
import ec.edu.mentora.idn.interfaces.rest.model.CreateLocalAccountRequest;
import ec.edu.mentora.idn.interfaces.rest.model.LocalAccountResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter that gives people local accounts. */
@RestController
public class LocalAccountController implements LocalAccountsApi {
  private final CreateLocalAccountUseCase accounts;

  public LocalAccountController(CreateLocalAccountUseCase accounts) {
    this.accounts = accounts;
  }

  @Override
  public ResponseEntity<LocalAccountResponse> createLocalAccount(
      CreateLocalAccountRequest request) {
    return LocalAccountAnswers.of(
        accounts.execute(TenantContext.require(), request.getPersonId(), name(request)));
  }

  private static PersonName name(CreateLocalAccountRequest request) {
    try {
      return new PersonName(request.getFirstName(), request.getSecondName(), request.getSurname());
    } catch (IllegalArgumentException unwritable) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "A name has letters a user name cannot be written with");
    }
  }
}
