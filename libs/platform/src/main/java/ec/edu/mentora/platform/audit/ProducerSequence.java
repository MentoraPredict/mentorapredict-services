package ec.edu.mentora.platform.audit;

import java.util.UUID;

/**
 * The number of each record a service publishes for an institution: it grows by one and is never
 * repeated, so that audit-service notices a missing record.
 */
@FunctionalInterface
public interface ProducerSequence {

  long next(UUID tenantId);
}
