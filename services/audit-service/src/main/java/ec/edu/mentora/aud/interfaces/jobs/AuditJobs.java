package ec.edu.mentora.aud.interfaces.jobs;

import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * The jobs that seal the chains, check them and look for anomalies. They are off until {@code
 * mentora.audit.jobs.enabled} is true, and a failure of one run never stops the next. Several
 * instances may run them at once: a checkpoint number and an alert key exist only once.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.audit.jobs.enabled", havingValue = "true")
@EnableScheduling
class AuditJobs {

  @Bean
  JobRunner auditJobRunner(IntegrityUseCase integrity, AnomalyUseCase anomalies) {
    return new JobRunner(integrity, anomalies);
  }

  /** Runs each job on its schedule. */
  static final class JobRunner {
    private static final Logger LOG = LoggerFactory.getLogger(JobRunner.class);

    private final IntegrityUseCase integrity;
    private final AnomalyUseCase anomalies;

    JobRunner(IntegrityUseCase integrity, AnomalyUseCase anomalies) {
      this.integrity = integrity;
      this.anomalies = anomalies;
    }

    @Scheduled(fixedDelayString = "${mentora.audit.jobs.seal-every:PT5M}")
    public void seal() {
      try {
        int sealed = integrity.sealAll();
        LOG.debug("Sealed the chains of {} institutions", sealed);
      } catch (RuntimeException failure) {
        LOG.error("Sealing the chains failed", failure);
      }
    }

    @Scheduled(fixedDelayString = "${mentora.audit.jobs.verify-every:PT1H}")
    public void verify() {
      try {
        int failures = integrity.verifyAll();
        if (failures > 0) {
          LOG.error("The chain of {} institutions does not verify", failures);
        }
      } catch (RuntimeException failure) {
        LOG.error("Verifying the chains failed", failure);
      }
    }

    @Scheduled(fixedDelayString = "${mentora.audit.jobs.detect-every:PT15M}")
    public void detect() {
      try {
        int raised = anomalies.detectAll();
        LOG.debug("Raised {} alerts", raised);
      } catch (RuntimeException failure) {
        LOG.error("Looking for anomalies failed", failure);
      }
    }
  }
}
