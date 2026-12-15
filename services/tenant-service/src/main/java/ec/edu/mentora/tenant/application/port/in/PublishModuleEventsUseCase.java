package ec.edu.mentora.tenant.application.port.in;

/** Publishes the module changes that were saved but not yet told to the other services. */
public interface PublishModuleEventsUseCase {

  /**
   * Publishes pending events, oldest first, up to a batch. The first one that fails stays pending
   * and stops the batch, so the order of the events of a module is kept.
   *
   * @return how many events were published
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException while the institution is
   *     not installed or the broker does not answer
   */
  int publishPending();
}
