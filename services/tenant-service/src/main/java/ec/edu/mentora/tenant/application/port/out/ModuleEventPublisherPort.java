package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.util.UUID;

/** Tells the other services that a module was turned on or off. */
public interface ModuleEventPublisherPort {

  /**
   * Returns only when the broker has the event.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException when it does not
   */
  void publish(UUID institutionId, ModuleSwitched event);
}
