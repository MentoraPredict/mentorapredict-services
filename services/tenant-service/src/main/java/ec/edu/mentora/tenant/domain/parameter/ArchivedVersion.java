package ec.edu.mentora.tenant.domain.parameter;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A version that was archived before it started. It is kept in the history but it no longer counts
 * as in force, as scheduled, or for the order of the versions.
 *
 * @param version the version as it was added
 * @param archivedBy who archived it, or null when the token does not identify a person
 * @param archivedAt when it was archived
 */
public record ArchivedVersion(
    ParameterVersion version, @Nullable UUID archivedBy, Instant archivedAt) {}
