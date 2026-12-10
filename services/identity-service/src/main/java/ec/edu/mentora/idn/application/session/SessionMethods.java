package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Tells whether the method that opened a session is still offered. */
@UseCase
public final class SessionMethods {
  private final SignInMethods local;
  private final AccessProviderUseCase offered;

  public SessionMethods(SignInMethods local, AccessProviderUseCase offered) {
    this.local = local;
    this.offered = offered;
  }

  boolean offered(UUID institutionId, SessionSource source) {
    if (source.method() == ProviderKind.LOCAL) {
      return local.localOffered(institutionId);
    }
    return offered.loginMethods(institutionId).stream()
        .anyMatch(method -> method.kind() == source.method());
  }
}
