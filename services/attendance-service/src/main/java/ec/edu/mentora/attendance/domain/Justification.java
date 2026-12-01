package ec.edu.mentora.attendance.domain;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Justification(
    UUID id,
    UUID tenantId,
    UUID attendanceRecordId,
    UUID representativeId,
    String reason,
    String evidenceObjectKey,
    Status status,
    Instant requestedAt,
    @Nullable UUID reviewerId,
    @Nullable Instant reviewedAt,
    @Nullable String rejectionReason) {

  public enum Status {
    REQUESTED,
    APPROVED,
    REJECTED
  }

  public Justification {
    validateRequiredFields(
        new RequiredFields(
            id,
            tenantId,
            attendanceRecordId,
            representativeId,
            reason,
            evidenceObjectKey,
            status,
            requestedAt));
    validateDecisionFields(status, reviewerId, reviewedAt, rejectionReason);
  }

  private static void validateRequiredFields(RequiredFields fields) {
    validateIdentifiers(fields);
    validateReasonAndEvidence(fields);
    validateRequestTimestamp(fields);
  }

  private static void validateIdentifiers(RequiredFields fields) {
    if (fields.id() == null
        || fields.tenantId() == null
        || fields.attendanceRecordId() == null
        || fields.representativeId() == null) {
      throw new IllegalArgumentException("A justification requires valid identifiers");
    }
  }

  private static void validateReasonAndEvidence(RequiredFields fields) {
    if (fields.reason() == null
        || fields.reason().isBlank()
        || fields.evidenceObjectKey() == null
        || fields.evidenceObjectKey().isBlank()) {
      throw new IllegalArgumentException("A justification requires a reason and evidence");
    }
  }

  private static void validateRequestTimestamp(RequiredFields fields) {
    if (fields.status() == null || fields.requestedAt() == null) {
      throw new IllegalArgumentException("A justification requires a status and request timestamp");
    }
  }

  private record RequiredFields(
      UUID id,
      UUID tenantId,
      UUID attendanceRecordId,
      UUID representativeId,
      String reason,
      String evidenceObjectKey,
      Status status,
      Instant requestedAt) {}

  private static void validateDecisionFields(
      Status status,
      @Nullable UUID reviewerId,
      @Nullable Instant reviewedAt,
      @Nullable String rejectionReason) {
    validateRequestedState(status, reviewerId, reviewedAt, rejectionReason);
    validateReviewer(status, reviewerId, reviewedAt);
    validateRejection(status, rejectionReason);
    validateApproval(status, rejectionReason);
  }

  private static void validateRequestedState(
      Status status,
      @Nullable UUID reviewerId,
      @Nullable Instant reviewedAt,
      @Nullable String rejectionReason) {
    if (status == Status.REQUESTED
        && hasDecisionMetadata(reviewerId, reviewedAt, rejectionReason)) {
      throw new IllegalArgumentException("A requested justification cannot contain a decision");
    }
  }

  private static void validateReviewer(
      Status status, @Nullable UUID reviewerId, @Nullable Instant reviewedAt) {
    if (status != Status.REQUESTED && (reviewerId == null || reviewedAt == null)) {
      throw new IllegalArgumentException("A decision requires a reviewer and timestamp");
    }
  }

  private static void validateRejection(Status status, @Nullable String rejectionReason) {
    if (status == Status.REJECTED && (rejectionReason == null || rejectionReason.isBlank())) {
      throw new IllegalArgumentException("A rejection reason is required");
    }
  }

  private static void validateApproval(Status status, @Nullable String rejectionReason) {
    if (status == Status.APPROVED && rejectionReason != null) {
      throw new IllegalArgumentException(
          "An approved justification cannot have a rejection reason");
    }
  }

  private static boolean hasDecisionMetadata(
      @Nullable UUID reviewerId, @Nullable Instant reviewedAt, @Nullable String rejectionReason) {
    return reviewerId != null || reviewedAt != null || rejectionReason != null;
  }
}
