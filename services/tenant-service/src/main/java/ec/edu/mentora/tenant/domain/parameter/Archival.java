package ec.edu.mentora.tenant.domain.parameter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Who archives a version, when, and which day is today for the rule that only a version that has
 * not started can be archived.
 *
 * @param authorId who asked for it, or null when the token does not identify a person
 * @param at the instant of the request
 * @param today today in the time zone of the institution
 */
public record Archival(@Nullable UUID authorId, Instant at, LocalDate today) {}
