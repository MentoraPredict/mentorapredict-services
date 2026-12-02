package ec.edu.mentora.idn.application.port.in;

import java.util.List;
import java.util.UUID;

/** Reads the access methods of an institution in the order the login screen offers them. */
public interface ReadAccessMethodsUseCase {
  /**
   * An institution that never configured its methods has only its own accounts enabled.
   *
   * @throws IllegalStateException when the storage cannot be reached
   */
  List<AccessMethodView> execute(UUID institutionId);
}
