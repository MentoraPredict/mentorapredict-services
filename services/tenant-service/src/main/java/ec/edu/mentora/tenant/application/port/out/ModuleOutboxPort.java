package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.util.UUID;
import java.util.function.Consumer;

/** The module changes that were saved and are waiting to be told to the other services. */
public interface ModuleOutboxPort {

  /**
   * Hands the oldest pending event to the delivery and marks it published only if the delivery
   * returns; when it throws, the event stays pending and the exception goes up.
   *
   * @return false when there was nothing to deliver
   */
  boolean deliverNext(UUID institutionId, Consumer<ModuleSwitched> delivery);
}
