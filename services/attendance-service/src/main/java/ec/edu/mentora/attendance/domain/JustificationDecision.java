package ec.edu.mentora.attendance.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record JustificationDecision(
    UUID reviewerId,
    Justification.Status status,
    Instant reviewedAt,
    Optional<String> rejectionReason) {}
