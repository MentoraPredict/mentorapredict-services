package ec.edu.mentora.idn.domain.history;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Who did it. The name is the local user name, when the author has one. */
public record HistoryAuthor(UUID userId, @Nullable String username) {}
