package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import java.util.List;
import java.util.UUID;

/** Lists what the login screen of an institution offers, before anybody has signed in. */
public interface ListLoginMethodsUseCase {

  /**
   * Only enabled providers that can be used, in the configured order. When none qualifies, the
   * Keycloak accounts are offered so nobody is left without a way in.
   *
   * @throws ServiceUnavailableException when the storage cannot be reached
   */
  List<AccessProvider> execute(UUID institutionId);
}
