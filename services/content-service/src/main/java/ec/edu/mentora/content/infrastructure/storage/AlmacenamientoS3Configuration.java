package ec.edu.mentora.content.infrastructure.storage;

import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Wires the S3 presigner used for signed upload links. LocalStack receives an explicit endpoint and
 * path-style access; creating the presigner does not contact S3.
 */
@Configuration(proxyBeanMethods = false)
class AlmacenamientoS3Configuration {

  @Bean(destroyMethod = "close")
  S3Presigner s3Presigner(
      @Value("${cnt.s3.region:${AWS_DEFAULT_REGION:us-east-1}}") String region,
      @Value("${cnt.s3.endpoint:${S3_ENDPOINT:}}") String endpoint,
      @Value("${cnt.s3.access-key:${AWS_ACCESS_KEY_ID:test}}") String accessKey,
      @Value("${cnt.s3.secret-key:${AWS_SECRET_ACCESS_KEY:test}}") String secretKey) {
    S3Presigner.Builder builder =
        S3Presigner.builder()
            .region(Region.of(region))
            .credentialsProvider(
                StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
    if (endpoint != null && !endpoint.isBlank()) {
      builder.endpointOverride(URI.create(endpoint.trim()));
    }
    return builder.build();
  }

  @Bean
  FirmadorEnlacesSubida firmadorEnlacesSubida(
      S3Presigner s3Presigner,
      @Value("${cnt.s3.bucket:${S3_BUCKET:mentora-local-content}}") String bucket) {
    return new S3FirmadorEnlacesSubida(s3Presigner, bucket);
  }
}
