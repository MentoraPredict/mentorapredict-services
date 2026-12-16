package ec.edu.mentora.aud.domain.breach;

import java.util.UUID;

/**
 * Data the breach reached, by identifier: the service that owns it knows whose it is.
 *
 * @param resourceType the kind of resource
 * @param resourceId the resource
 */
public record AffectedResource(String resourceType, UUID resourceId) {}
