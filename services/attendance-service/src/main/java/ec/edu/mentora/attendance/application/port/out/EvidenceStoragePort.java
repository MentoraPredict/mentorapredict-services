package ec.edu.mentora.attendance.application.port.out;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public interface EvidenceStoragePort {
  UploadGrant createUploadGrant(String objectKey, String contentType, long contentLength);

  EvidenceMetadata inspect(String objectKey);

  DownloadGrant createDownloadGrant(String objectKey);

  record UploadGrant(String objectKey, String url, Instant expiresAt, String requiredContentType) {}

  record EvidenceMetadata(boolean exists, @Nullable String contentType, long contentLength) {}

  record DownloadGrant(String url, Instant expiresAt) {}
}
