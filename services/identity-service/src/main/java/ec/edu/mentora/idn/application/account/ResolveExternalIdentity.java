package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.ResolveExternalIdentityUseCase;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.domain.account.ExternalIdentity;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/** Looks the identity up. It never creates or links a user on its own. */
@UseCase
public final class ResolveExternalIdentity implements ResolveExternalIdentityUseCase {
  private final UserIdentityStorePort identities;

  public ResolveExternalIdentity(UserIdentityStorePort identities) {
    this.identities = identities;
  }

  @Override
  public Optional<UUID> execute(UUID institutionId, ExternalIdentity identity) {
    return identities.findUser(institutionId, identity);
  }
}
