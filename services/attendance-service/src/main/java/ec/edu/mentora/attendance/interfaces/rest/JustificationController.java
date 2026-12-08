package ec.edu.mentora.attendance.interfaces.rest;

import ec.edu.mentora.attendance.application.JustificationService;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.DownloadGrant;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.UploadGrant;
import ec.edu.mentora.attendance.domain.Justification;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
@RequestMapping("/v1/justificaciones")
class JustificationController {
  private final JustificationService service;

  JustificationController(JustificationService service) {
    this.service = service;
  }

  @PostMapping("/evidencias/upload-url")
  @PreAuthorize("hasRole('REP')")
  ResponseEntity<UploadUrlResponse> createUploadUrl(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @Valid @RequestBody CreateUploadUrlRequest request) {
    UploadGrant grant =
        service.createEvidenceUploadGrant(
            tenantId, request.attendanceRecordId(), request.contentType(), request.contentLength());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            new UploadUrlResponse(
                grant.objectKey(), grant.url(), grant.requiredContentType(), grant.expiresAt()));
  }

  @PostMapping
  @PreAuthorize("hasRole('REP')")
  ResponseEntity<JustificationResponse> request(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @Valid @RequestBody CreateJustificationRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            JustificationResponse.from(
                service.request(
                    tenantId,
                    request.attendanceRecordId(),
                    request.reason(),
                    request.evidenceObjectKey())));
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('REP', 'DOC', 'EST', 'INS', 'AUT', 'ADM')")
  JustificationResponse get(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID id) {
    return JustificationResponse.from(service.get(tenantId, id));
  }

  @PostMapping("/{id}/approval")
  @PreAuthorize("hasRole('DOC')")
  JustificationResponse approve(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID id) {
    return JustificationResponse.from(service.approve(tenantId, id));
  }

  @PostMapping("/{id}/rejection")
  @PreAuthorize("hasRole('DOC')")
  JustificationResponse reject(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID id,
      @Valid @RequestBody RejectRequest request) {
    return JustificationResponse.from(service.reject(tenantId, id, request.reason()));
  }

  @GetMapping("/{id}/evidence")
  @PreAuthorize("hasAnyRole('REP', 'DOC', 'EST', 'INS', 'AUT', 'ADM')")
  DownloadUrlResponse evidence(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID id) {
    DownloadGrant grant = service.createEvidenceDownloadGrant(tenantId, id);
    return new DownloadUrlResponse(grant.url(), grant.expiresAt());
  }

  record CreateUploadUrlRequest(
      @NotNull UUID attendanceRecordId,
      @NotBlank @Pattern(regexp = "application/pdf|image/jpeg|image/png") String contentType,
      @Positive @Max(10485760) long contentLength) {}

  record CreateJustificationRequest(
      @NotNull UUID attendanceRecordId,
      @NotBlank @Size(max = 2000) String reason,
      @NotBlank @Size(max = 1024) String evidenceObjectKey) {}

  record RejectRequest(@NotBlank @Size(max = 1000) String reason) {}

  record UploadUrlResponse(
      String objectKey, String uploadUrl, String requiredContentType, Instant expiresAt) {}

  record DownloadUrlResponse(String downloadUrl, Instant expiresAt) {}

  record JustificationResponse(
      UUID id,
      UUID attendanceRecordId,
      UUID representativeId,
      String reason,
      String status,
      Instant requestedAt,
      @Nullable UUID reviewerId,
      @Nullable Instant reviewedAt,
      @Nullable String rejectionReason) {
    static JustificationResponse from(Justification item) {
      return new JustificationResponse(
          item.id(),
          item.attendanceRecordId(),
          item.representativeId(),
          item.reason(),
          item.status().name(),
          item.requestedAt(),
          item.reviewerId(),
          item.reviewedAt(),
          item.rejectionReason());
    }
  }
}
