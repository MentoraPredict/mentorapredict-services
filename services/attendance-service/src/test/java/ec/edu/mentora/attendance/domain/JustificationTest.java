package ec.edu.mentora.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JustificationTest {

  private static final UUID ID = UUID.randomUUID();
  private static final UUID TENANT_ID = UUID.randomUUID();
  private static final UUID RECORD_ID = UUID.randomUUID();
  private static final UUID REPRESENTATIVE_ID = UUID.randomUUID();
  private static final Instant REQUESTED_AT = Instant.parse("2026-11-30T10:00:00Z");

  @Test
  void acceptsARequestedJustification() {
    Justification item = requested();
    assertThat(item.status()).isEqualTo(Justification.Status.REQUESTED);
    assertThat(item.reviewerId()).isNull();
  }

  @Test
  void acceptsFileServiceEvidenceWithoutALegacyObjectKey() {
    Justification item =
        new Justification(
            ID,
            TENANT_ID,
            RECORD_ID,
            REPRESENTATIVE_ID,
            "Reason",
            null,
            Justification.Status.REQUESTED,
            REQUESTED_AT,
            null,
            null,
            null,
            "file-123",
            "request-123");

    assertThat(item.evidenceObjectKey()).isNull();
    assertThat(item.evidenceFileId()).isEqualTo("file-123");
    assertThat(item.idempotencyKey()).isEqualTo("request-123");
  }

  @Test
  void acceptsAnApprovedJustification() {
    Justification item =
        new Justification(
            ID,
            TENANT_ID,
            RECORD_ID,
            REPRESENTATIVE_ID,
            "Reason",
            "tenants/evidence.pdf",
            Justification.Status.APPROVED,
            REQUESTED_AT,
            UUID.randomUUID(),
            REQUESTED_AT.plusSeconds(60),
            null);
    assertThat(item.status()).isEqualTo(Justification.Status.APPROVED);
  }

  @Test
  void acceptsARejectedJustificationWithAReason() {
    Justification item =
        new Justification(
            ID,
            TENANT_ID,
            RECORD_ID,
            REPRESENTATIVE_ID,
            "Reason",
            "tenants/evidence.pdf",
            Justification.Status.REJECTED,
            REQUESTED_AT,
            UUID.randomUUID(),
            REQUESTED_AT.plusSeconds(60),
            "Evidence is unreadable");
    assertThat(item.rejectionReason()).isEqualTo("Evidence is unreadable");
  }

  @Test
  void rejectsBlankReasonOrEvidenceKey() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new Justification(
                    ID,
                    TENANT_ID,
                    RECORD_ID,
                    REPRESENTATIVE_ID,
                    " ",
                    "tenants/evidence.pdf",
                    Justification.Status.REQUESTED,
                    REQUESTED_AT,
                    null,
                    null,
                    null));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new Justification(
                    ID,
                    TENANT_ID,
                    RECORD_ID,
                    REPRESENTATIVE_ID,
                    "Reason",
                    " ",
                    Justification.Status.REQUESTED,
                    REQUESTED_AT,
                    null,
                    null,
                    null));
  }

  @Test
  void requestedStateCannotContainDecisionMetadata() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new Justification(
                    ID,
                    TENANT_ID,
                    RECORD_ID,
                    REPRESENTATIVE_ID,
                    "Reason",
                    "tenants/evidence.pdf",
                    Justification.Status.REQUESTED,
                    REQUESTED_AT,
                    UUID.randomUUID(),
                    null,
                    null));
  }

  @Test
  void decidedStateRequiresReviewerAndTimestamp() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new Justification(
                    ID,
                    TENANT_ID,
                    RECORD_ID,
                    REPRESENTATIVE_ID,
                    "Reason",
                    "tenants/evidence.pdf",
                    Justification.Status.APPROVED,
                    REQUESTED_AT,
                    null,
                    null,
                    null));
  }

  @Test
  void rejectedStateRequiresARejectionReason() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new Justification(
                    ID,
                    TENANT_ID,
                    RECORD_ID,
                    REPRESENTATIVE_ID,
                    "Reason",
                    "tenants/evidence.pdf",
                    Justification.Status.REJECTED,
                    REQUESTED_AT,
                    UUID.randomUUID(),
                    REQUESTED_AT.plusSeconds(60),
                    " "));
  }

  @Test
  void approvedStateCannotContainARejectionReason() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new Justification(
                    ID,
                    TENANT_ID,
                    RECORD_ID,
                    REPRESENTATIVE_ID,
                    "Reason",
                    "tenants/evidence.pdf",
                    Justification.Status.APPROVED,
                    REQUESTED_AT,
                    UUID.randomUUID(),
                    REQUESTED_AT.plusSeconds(60),
                    "Not approved"));
  }

  private static Justification requested() {
    return new Justification(
        ID,
        TENANT_ID,
        RECORD_ID,
        REPRESENTATIVE_ID,
        "Reason",
        "tenants/evidence.pdf",
        Justification.Status.REQUESTED,
        REQUESTED_AT,
        null,
        null,
        null);
  }
}
