package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase;
import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase;
import ec.edu.mentora.idn.domain.account.PersonName;
import ec.edu.mentora.idn.interfaces.rest.api.AccountsApi;
import ec.edu.mentora.idn.interfaces.rest.api.AdministrativeAccountsApi;
import ec.edu.mentora.idn.interfaces.rest.api.LocalAccountsApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccountResponse;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAccountRequest;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAdministrativeAccountRequest;
import ec.edu.mentora.idn.interfaces.rest.model.CreateLocalAccountRequest;
import ec.edu.mentora.idn.interfaces.rest.model.LocalAccountResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter of the creation of accounts: the institutional account of a person, the local
 * account of a person and the accounts that administer the system.
 */
@RestController
public class AccountController
    implements AccountsApi, LocalAccountsApi, AdministrativeAccountsApi {

  private final PersonAccountUseCase people;
  private final LocalAccountUseCase locals;

  public AccountController(PersonAccountUseCase people, LocalAccountUseCase locals) {
    this.people = people;
    this.locals = locals;
  }

  @Override
  public ResponseEntity<AccountResponse> createAccount(CreateAccountRequest request) {
    var result =
        people.createAccount(TenantContext.require(), request.getPersonId(), request.getEmail());
    return switch (result.status()) {
      case CREATED ->
          ResponseEntity.status(HttpStatus.CREATED)
              .body(new AccountResponse(Objects.requireNonNull(result.accountId())));
      case ALREADY_CREATED ->
          ResponseEntity.ok(new AccountResponse(Objects.requireNonNull(result.accountId())));
      case PERSON_NOT_CONFIRMED -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case CONFLICT -> throw new ResponseStatusException(HttpStatus.CONFLICT);
    };
  }

  @Override
  public ResponseEntity<LocalAccountResponse> createLocalAccount(
      CreateLocalAccountRequest request) {
    return answer(
        locals.createForPerson(TenantContext.require(), request.getPersonId(), name(request)));
  }

  @Override
  public ResponseEntity<LocalAccountResponse> createAdministrativeAccount(
      CreateAdministrativeAccountRequest request) {
    CreateLocalAccountResult result =
        locals.createAdministrator(TenantContext.require(), request.getUsername());
    if (result.status() == CreateLocalAccountResult.Status.CONFLICT) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "The user name belongs to another account");
    }
    return answer(result);
  }

  private static PersonName name(CreateLocalAccountRequest request) {
    try {
      return new PersonName(request.getFirstName(), request.getSecondName(), request.getSurname());
    } catch (IllegalArgumentException unwritable) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "A name has letters a user name cannot be written with");
    }
  }

  private static ResponseEntity<LocalAccountResponse> answer(CreateLocalAccountResult result) {
    return switch (result.status()) {
      case CREATED -> issued(HttpStatus.CREATED, result);
      case REISSUED -> issued(HttpStatus.OK, result);
      case PERSON_NOT_CONFIRMED -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case CONFLICT ->
          throw new ResponseStatusException(
              HttpStatus.CONFLICT, "The person already chose a password for their account");
    };
  }

  private static ResponseEntity<LocalAccountResponse> issued(
      HttpStatus status, CreateLocalAccountResult result) {
    var issued = Objects.requireNonNull(result.issued());
    return ResponseEntity.status(status)
        .body(
            new LocalAccountResponse(
                issued.userId(), issued.username(), issued.temporaryPassword()));
  }
}
