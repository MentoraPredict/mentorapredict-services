package ec.edu.mentora.idn.domain.history;

import java.time.Instant;
import java.util.UUID;

public record HistoryEntry(UUID id, Instant at, HistoryAuthor author, HistoryContent content) {}
