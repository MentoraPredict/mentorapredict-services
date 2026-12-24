package ec.edu.mentora.tenant.infrastructure.valkey;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.SyncInstitutionUseCase;
import ec.edu.mentora.tenant.application.port.out.InstallationSourcePort;
import ec.edu.mentora.tenant.application.port.out.InstitutionStatePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Wires the Valkey side of the service and the loop that installs the institution and publishes its
 * state. Tests without Valkey turn it off with {@code mentora.tenant.sync.enabled=false}.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
    name = "mentora.tenant.sync.enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableScheduling
class InstitutionSyncConfiguration {

  @Bean(destroyMethod = "close")
  ValkeyConnection tenantValkey(@Value("${mentora.authorization-state.valkey-url}") String url) {
    return ValkeyConnection.to(url);
  }

  @Bean
  InstallationSourcePort installationSource(ValkeyConnection tenantValkey) {
    return new ValkeyInstallationSource(tenantValkey);
  }

  @Bean
  InstitutionStatePort institutionState(ValkeyConnection tenantValkey) {
    return new ValkeyInstitutionState(tenantValkey);
  }

  @Bean
  @DependsOnDatabaseInitialization
  InstitutionSynchronizer institutionSynchronizer(SyncInstitutionUseCase sync) {
    return new InstitutionSynchronizer(sync);
  }

  /**
   * Repeats the synchronization. Until identity-service publishes the installation it fails at
   * every turn, and that is expected: it is logged as a warning without a stack trace.
   */
  static final class InstitutionSynchronizer {
    private static final Logger LOG = LoggerFactory.getLogger(InstitutionSynchronizer.class);

    private final SyncInstitutionUseCase sync;

    InstitutionSynchronizer(SyncInstitutionUseCase sync) {
      this.sync = sync;
    }

    @Scheduled(fixedDelayString = "${mentora.tenant.sync.delay-ms:5000}")
    public void synchronize() {
      try {
        sync.execute();
      } catch (ServiceUnavailableException unavailable) {
        LOG.warn("Institution not synchronized: {}", unavailable.getMessage());
      }
    }
  }
}
