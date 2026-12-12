package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.util.UUID;

/** Tells the other services what happened to the institution. */
public interface EventPublisherPort {

  /**
   * Returns only when the broker has the event.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException when it does not
   */
  void publish(UUID institutionId, TenantEvent event);
}
