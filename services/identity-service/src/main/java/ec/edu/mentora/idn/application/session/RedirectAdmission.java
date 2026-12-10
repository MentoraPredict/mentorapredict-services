package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInOutcome;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/**
 * Decides whether what a provider says gets a code, and writes the attempt down. Being known by the
 * provider is not enough: the person needs an account of the institution.
 */
@UseCase
public final class RedirectAdmission {
  private final LinkedUsers users;
  private final OneTimeSignIns signIns;
  private final SignInAudit audit;

  public RedirectAdmission(LinkedUsers users, OneTimeSignIns signIns, SignInAudit audit) {
    this.users = users;
    this.signIns = signIns;
    this.audit = audit;
  }

  Optional<String> admit(
      ProviderRef provider, SignInOutcome outcome, PendingSignIn pending, String address) {
    UUID institutionId = provider.institutionId();
    if (outcome instanceof SignInOutcome.Authenticated person) {
      SessionSource source = SessionSource.of(provider.kind(), person.authenticationMethods());
      return users.transaction(
          institutionId,
          () -> {
            Optional<UUID> user = users.admitted(provider, person.externalSubject(), source);
            audit.providerSignIn(institutionId, user.orElse(null), address);
            return user.map(
                id -> signIns.issue(institutionId, until -> pending.grant(id, source, until)));
          });
    }
    return users.transaction(
        institutionId,
        () -> {
          audit.providerSignIn(institutionId, null, address);
          return Optional.empty();
        });
  }
}
