package ec.edu.mentora.content.infrastructure.storage;

import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Signs direct PUT links to S3 or LocalStack.
 *
 * <p>The object key is derived from the tenant, content and file identifiers and never stored or
 * exposed by CNT. The presigned request binds the allowed type and length, allows one PUT of the
 * expected object through {@code If-None-Match: *} and expires at the saga deadline. CNT only
 * signs; it never downloads, moves or renders bytes.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
public class S3FirmadorEnlacesSubida implements FirmadorEnlacesSubida {

  private final S3Presigner presigner;
  private final String bucket;

  @SuppressFBWarnings(
      value = "CT_CONSTRUCTOR_THROW",
      justification = "Fail-fast validation of the configured upload bucket.")
  public S3FirmadorEnlacesSubida(S3Presigner presigner, String bucket) {
    if (bucket == null || bucket.isBlank()) {
      throw new IllegalArgumentException("The upload S3 bucket must be configured");
    }
    this.presigner = presigner;
    this.bucket = bucket.trim();
  }

  @Override
  public EnlaceFirmado firmarPut(
      UUID tenantId,
      UUID contenidoId,
      UUID archivoId,
      String tipoMime,
      long tamanoBytes,
      Instant ahora,
      Instant expiraEn) {
    Duration vigencia = Duration.between(ahora, expiraEn);
    if (vigencia.isNegative() || vigencia.isZero()) {
      throw new IllegalArgumentException("The signed upload link must expire in the future");
    }
    PutObjectRequest put =
        PutObjectRequest.builder()
            .bucket(bucket)
            .key(claveObjeto(tenantId, contenidoId, archivoId))
            .contentType(tipoMime)
            .contentLength(tamanoBytes)
            .ifNoneMatch("*")
            .build();
    PutObjectPresignRequest peticion =
        PutObjectPresignRequest.builder().signatureDuration(vigencia).putObjectRequest(put).build();
    PresignedPutObjectRequest firmada = presigner.presignPutObject(peticion);
    return new EnlaceFirmado(firmada.url().toString(), expiraEn, "PUT");
  }

  /** Server-derived key; it is never persisted in CNT nor returned separately from the link. */
  static String claveObjeto(UUID tenantId, UUID contenidoId, UUID archivoId) {
    return "instituciones/" + tenantId + "/contenidos/" + contenidoId + "/archivos/" + archivoId;
  }
}
