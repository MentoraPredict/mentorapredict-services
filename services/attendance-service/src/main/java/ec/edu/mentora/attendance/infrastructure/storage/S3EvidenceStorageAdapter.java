package ec.edu.mentora.attendance.infrastructure.storage;

import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class S3EvidenceStorageAdapter implements EvidenceStoragePort {
  private static final Duration TTL = Duration.ofMinutes(10);
  private final S3Client s3;
  private final S3Presigner presigner;
  private final ClockProvider clock;
  private final String bucket;

  S3EvidenceStorageAdapter(
      S3Client s3,
      S3Presigner presigner,
      ClockProvider clock,
      @Value("${mentora.attendance.evidence.bucket}") String bucket) {
    this.s3 = s3;
    this.presigner = presigner;
    this.clock = clock;
    this.bucket = bucket;
  }

  @Override
  public UploadGrant createUploadGrant(String key, String type, long size) {
    PutObjectRequest put =
        PutObjectRequest.builder()
            .bucket(bucket)
            .key(key)
            .contentType(type)
            .contentLength(size)
            .build();
    var request =
        PutObjectPresignRequest.builder().signatureDuration(TTL).putObjectRequest(put).build();
    var signed = presigner.presignPutObject(request);
    return new UploadGrant(key, signed.url().toString(), clock.clock().instant().plus(TTL), type);
  }

  @Override
  public EvidenceMetadata inspect(String key) {
    try {
      var result = s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
      return new EvidenceMetadata(
          true, result.contentType(), result.contentLength() == null ? 0 : result.contentLength());
    } catch (S3Exception exception) {
      if (exception.statusCode() == 404) {
        return new EvidenceMetadata(false, null, 0);
      }
      throw exception;
    }
  }

  @Override
  public DownloadGrant createDownloadGrant(String key) {
    GetObjectRequest get = GetObjectRequest.builder().bucket(bucket).key(key).build();
    var request =
        GetObjectPresignRequest.builder().signatureDuration(TTL).getObjectRequest(get).build();
    var signed = presigner.presignGetObject(request);
    return new DownloadGrant(signed.url().toString(), clock.clock().instant().plus(TTL));
  }
}
