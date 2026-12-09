package ec.edu.mentora.attendance.infrastructure.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
class S3EvidenceConfiguration {
  @Bean(destroyMethod = "close")
  S3Client evidenceS3Client(@Value("${mentora.attendance.evidence.region}") String region) {
    return S3Client.builder().region(Region.of(region)).build();
  }

  @Bean(destroyMethod = "close")
  S3Presigner evidenceS3Presigner(@Value("${mentora.attendance.evidence.region}") String region) {
    return S3Presigner.builder().region(Region.of(region)).build();
  }
}
