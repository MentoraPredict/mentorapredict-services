package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test support: the API tests run without a database, which would reject every token. Here nobody
 * has been revoked; a test about revocation replaces this store with a mock.
 */
@TestConfiguration(proxyBeanMethods = false)
class NoSessionRevocations {

  @Bean
  @Primary
  SessionRevocationStorePort emptySessionRevocationStore() {
    return new SessionRevocationStorePort() {
      @Override
      public Optional<SessionRevocation> revoke(
          UUID institutionId, UUID userId, Instant revokedBefore) {
        return Optional.empty();
      }

      @Override
      public Optional<SessionRevocation> find(UUID institutionId, UUID userId) {
        return Optional.empty();
      }

      @Override
      public boolean isSessionEnded(UUID institutionId, UUID sessionId) {
        return false;
      }

      @Override
      public boolean hasProviderAccount(UUID institutionId, UUID userId) {
        return false;
      }
    };
  }
}
