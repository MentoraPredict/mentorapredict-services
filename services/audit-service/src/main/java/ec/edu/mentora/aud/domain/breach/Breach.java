package ec.edu.mentora.aud.domain.breach;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A security breach an institution registered: what was known, when, and which part of the trail it
 * covers. The people concerned have to be told within a day of knowing it.
 *
 * @param id the breach
 * @param tenantId the institution
 * @param registeredAt when it was registered
 * @param registeredBy who registered it
 * @param knownAt when the institution learned of it
 * @param summary what happened, without personal data
 * @param from start of the period it covers, inclusive
 * @param to end of the period, exclusive
 * @param actorId the account the accesses came from, when it is known
 * @param resourceType the kind of resource it reached, when it is limited to one
 */
public record Breach(
    UUID id,
    UUID tenantId,
    Instant registeredAt,
    UUID registeredBy,
    Instant knownAt,
    String summary,
    Instant from,
    Instant to,
    @Nullable UUID actorId,
    @Nullable String resourceType) {
  private static final Duration NOTICE_PERIOD = Duration.ofHours(24);
  private static final int MAX_SUMMARY = 2000;

  public Breach {
    if (summary.isBlank() || summary.length() > MAX_SUMMARY) {
      throw new IllegalArgumentException("A breach needs a summary of up to 2000 characters");
    }
    if (!from.isBefore(to)) {
      throw new IllegalArgumentException("The period of a breach starts before it ends");
    }
    if (knownAt.isAfter(registeredAt)) {
      throw new IllegalArgumentException("A breach cannot be known in the future");
    }
  }

  /** When the people concerned must have been told. */
  public Instant noticeDeadline() {
    return knownAt.plus(NOTICE_PERIOD);
  }
}
