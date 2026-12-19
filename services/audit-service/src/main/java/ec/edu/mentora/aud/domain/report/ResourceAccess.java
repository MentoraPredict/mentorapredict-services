package ec.edu.mentora.aud.domain.report;

import ec.edu.mentora.aud.domain.record.RecordResult;
import java.time.Instant;
import java.util.List;

/**
 * One access to a resource as the report tells it: when, with which roles, what for and whether it
 * went through. It never says who.
 *
 * @param occurredAt when the access happened
 * @param roles the roles the actor held then, as far as the trail shows; empty when unknown
 * @param purpose the declared purpose
 * @param result whether it went through
 */
public record ResourceAccess(
    Instant occurredAt, List<String> roles, String purpose, RecordResult result) {
  public ResourceAccess {
    roles = List.copyOf(roles);
  }
}
