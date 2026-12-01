package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.AccessMethodType;
import java.util.List;
import java.util.UUID;

/** Lists what the login screen of an institution offers, before anybody has signed in. */
public interface ListLoginMethodsUseCase {
  /**
   * Only enabled methods that are available, in the configured order. When none qualifies, the own
   * accounts are offered so nobody is left without a way in.
   *
   * @throws IllegalStateException when the storage cannot be reached
   */
  List<AccessMethodType> execute(UUID institutionId);
}
