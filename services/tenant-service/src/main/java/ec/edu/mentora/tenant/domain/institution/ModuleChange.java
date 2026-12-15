package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A request to turn a module on or off, with who made it and when.
 *
 * @param code code of the module
 * @param enabled true to turn it on, false to turn it off
 * @param authorId who asked for it, or null when the token does not identify a person
 * @param at when it was asked
 */
public record ModuleChange(String code, boolean enabled, @Nullable UUID authorId, Instant at) {}
