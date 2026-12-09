package ec.edu.mentora.idn.infrastructure.persistence;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The sessions of one user of an institution, except the kept one, if any. */
record UserScope(UUID institutionId, UUID userId, @Nullable UUID kept) {}
