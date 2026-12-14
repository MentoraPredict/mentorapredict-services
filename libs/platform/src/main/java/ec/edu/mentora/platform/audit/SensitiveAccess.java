package ec.edu.mentora.platform.audit;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * One read of sensitive data, without the data.
 *
 * @param actorId the user who reads
 * @param actorRoles the roles they hold, which is all a data subject is told about them
 * @param resourceType the kind of resource, such as {@code STUDENT}
 * @param resourceId the resource
 * @param purpose the declared purpose, up to 64 characters
 * @param allowed false for an attempt that was denied, which is recorded too
 * @param supportAccess true when the read happens under the exceptional access of support
 */
public record SensitiveAccess(
    UUID actorId,
    Set<String> actorRoles,
    String resourceType,
    UUID resourceId,
    String purpose,
    boolean allowed,
    boolean supportAccess) {

  public SensitiveAccess {
    Objects.requireNonNull(actorId, "actorId");
    Objects.requireNonNull(resourceType, "resourceType");
    Objects.requireNonNull(resourceId, "resourceId");
    Objects.requireNonNull(purpose, "purpose");
    actorRoles = Set.copyOf(actorRoles);
  }
}
