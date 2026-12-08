package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.CreateAccountUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.AccountsApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccountResponse;
import ec.edu.mentora.idn.interfaces.rest.model.CreateAccountRequest;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter for institutional account creation. */
@RestController
public class AccountController implements AccountsApi {
  private final CreateAccountUseCase accounts;

  public AccountController(CreateAccountUseCase accounts) {
    this.accounts = accounts;
  }

  @Override
  public ResponseEntity<AccountResponse> createAccount(CreateAccountRequest request) {
    var result =
        accounts.execute(TenantContext.require(), request.getPersonId(), request.getEmail());
    return switch (result.status()) {
      case CREATED ->
          ResponseEntity.status(HttpStatus.CREATED)
              .body(new AccountResponse(Objects.requireNonNull(result.accountId())));
      case ALREADY_CREATED ->
          ResponseEntity.ok(new AccountResponse(Objects.requireNonNull(result.accountId())));
      case PERSON_NOT_CONFIRMED -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case CONFLICT -> throw new ResponseStatusException(HttpStatus.CONFLICT);
      case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }
}
