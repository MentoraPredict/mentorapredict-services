package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.port.in.PublishEventsUseCase;
import ec.edu.mentora.tenant.application.port.in.ReadInstitutionIdUseCase;
import ec.edu.mentora.tenant.application.port.out.EventOutboxPort;
import ec.edu.mentora.tenant.application.port.out.EventPublisherPort;
import java.util.UUID;

/** Delivers the saved events of the institution one by one, keeping their order. */
@UseCase
public final class PublishEvents implements PublishEventsUseCase {
  /** More than this wait for the next turn, so one turn does not last long. */
  static final int BATCH = 50;

  private final ReadInstitutionIdUseCase institution;
  private final EventOutboxPort outbox;
  private final EventPublisherPort publisher;

  public PublishEvents(
      ReadInstitutionIdUseCase institution, EventOutboxPort outbox, EventPublisherPort publisher) {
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
