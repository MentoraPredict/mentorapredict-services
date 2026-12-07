package ec.edu.mentora.idn.infrastructure.authorizer;

import ec.edu.mentora.idn.application.port.in.authorizer.PublishAuthorizerStateUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;

/** Publishes the authorizer state over and over; a failure is retried on the next turn. */
final class AuthorizerStatePublisher {
  private final PublishAuthorizerStateUseCase publication;
  private final UUID institutionId;

  AuthorizerStatePublisher(PublishAuthorizerStateUseCase publication, UUID institutionId) {
    this.publication = publication;
    this.institutionId = institutionId;
  }

  @Scheduled(fixedDelayString = "${mentora.authorizer.publish-delay-ms:1000}")
  public void publish() {
    TenantContext.set(institutionId);
    try {
      publication.execute(institutionId);
    } finally {
      TenantContext.clear();
    }
  }
}
