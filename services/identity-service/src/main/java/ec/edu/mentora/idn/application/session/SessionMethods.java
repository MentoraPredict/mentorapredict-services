package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.LocalSignInMethod;
import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.session.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Tells whether the method that opened a session is still offered. */
@UseCase
public final class SessionMethods {
  private final LocalSignInMethod local;
  private final ListLoginMethodsUseCase offered;

  public SessionMethods(LocalSignInMethod local, ListLoginMethodsUseCase offered) {
    this.local = local;
    this.offered = offered;
  }

  boolean offered(UUID institutionId, SessionSource source) {
    if (source.method() == ProviderKind.LOCAL) {
      return local.offered(institutionId);
    }
    return offered.execute(institutionId).stream()
        .anyMatch(method -> method.kind() == source.method());
  }
}
