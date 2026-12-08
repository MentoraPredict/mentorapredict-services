package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.KeycloakChangeResult;
import ec.edu.mentora.idn.application.port.in.access.SaveKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

@UseCase
public final class SaveKeycloakConfiguration implements SaveKeycloakConfigurationUseCase {
  private final KeycloakProposals proposals;

  public SaveKeycloakConfiguration(KeycloakProposals proposals) {
    this.proposals = proposals;
  }

  @Override
  public KeycloakChangeResult execute(
      UUID institutionId, KeycloakCredentials proposed, boolean confirmed) {
    var checked = proposals.check(institutionId, proposed);
    if (checked.problem().isPresent()) {
      return new KeycloakChangeResult.Refused(checked.problem().get());
    }
    int stopping = confirmed ? 0 : proposals.stoppedBy(institutionId, checked.credentials());
    if (stopping > 0) {
      return new KeycloakChangeResult.ConfirmationNeeded(stopping);
    }
    proposals.keep(institutionId, checked.credentials());
    return new KeycloakChangeResult.Accepted();
  }
}
