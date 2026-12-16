package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.port.in.role.PermissionDenialUseCase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Test support: the API tests run without a database, where the denials cannot be read. */
@TestConfiguration(proxyBeanMethods = false)
class NoDenials {

  @Bean
  @Primary
  PermissionDenialUseCase nothingDenied() {
    return (institutionId, subject, permission) -> false;
  }
}
