package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase;
import ec.edu.mentora.idn.application.port.in.account.PasswordChange;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.PasswordChangesApi;
import ec.edu.mentora.idn.interfaces.rest.model.PasswordChangeRequest;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the change of password of a signed-in user. */
@RestController
public class PasswordChangeController implements PasswordChangesApi {
  private final ChangePasswordUseCase passwords;
  private final SignedInUser user;

  PasswordChangeController(ChangePasswordUseCase passwords, SignedInUser user) {
    this.passwords = passwords;
    this.user = user;
  }

  @Override
  public ResponseEntity<Void> changePassword(PasswordChangeRequest request) {
    try (PasswordChange change =
        new PasswordChange(
            user.id(), user.sessionId(), request.getCurrentPassword(), request.getNewPassword())) {
      return PasswordChangeAnswers.of(passwords.execute(TenantContext.require(), change));
    }
  }
}
