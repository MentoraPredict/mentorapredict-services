package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.List;
import java.util.UUID;

/** Reads the access providers of an institution in the order the login screen offers them. */
public interface ReadAccessProvidersUseCase {

  /**
   * An institution that never saved its providers has only its Keycloak accounts.
   *
   * @throws ServiceUnavailableException when the storage cannot be reached
   */
  List<AccessProviderView> execute(UUID institutionId);
}
