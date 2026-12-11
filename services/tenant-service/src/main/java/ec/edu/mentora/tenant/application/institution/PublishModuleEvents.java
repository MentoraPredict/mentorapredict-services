package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.port.in.PublishModuleEventsUseCase;
import ec.edu.mentora.tenant.application.port.in.ReadInstitutionIdUseCase;
import ec.edu.mentora.tenant.application.port.out.ModuleEventPublisherPort;
import ec.edu.mentora.tenant.application.port.out.ModuleOutboxPort;
import java.util.UUID;

/** Delivers the saved module changes one by one, keeping their order. */
@UseCase
public final class PublishModuleEvents implements PublishModuleEventsUseCase {
  /** More than this wait for the next turn, so one turn does not last long. */
  static final int BATCH = 50;

  private final ReadInstitutionIdUseCase institution;
  private final ModuleOutboxPort outbox;
  private final ModuleEventPublisherPort publisher;

  public PublishModuleEvents(
      ReadInstitutionIdUseCase institution,
      ModuleOutboxPort outbox,
      ModuleEventPublisherPort publisher) {
    this.institution = institution;
    this.outbox = outbox;
    this.publisher = publisher;
  }

  @Override
  public int publishPending() {
    UUID institutionId = institution.institutionId();
    int published = 0;
    while (published < BATCH
        && outbox.deliverNext(institutionId, event -> publisher.publish(institutionId, event))) {
      published++;
    }
    return published;
  }
}
