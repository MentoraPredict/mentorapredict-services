package ec.edu.mentora.content.infrastructure.scheduling;

import ec.edu.mentora.content.application.SagaArchivoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic reconciliation of upload sagas: retries once after the verdict deadline, quarantines
 * files whose verdict never arrives and refreshes the pending report source. Scheduling is enabled
 * only when {@code mentora.events.enabled} is true.
 */
@Component
public class SagaArchivoProgramador {

  private static final Logger LOG = LoggerFactory.getLogger(SagaArchivoProgramador.class);

  private final SagaArchivoService sagas;

  public SagaArchivoProgramador(SagaArchivoService sagas) {
    this.sagas = sagas;
  }

  @Scheduled(fixedDelayString = "${cnt.saga.reconciliacion-delay-ms:60000}")
  public void revisarSagas() {
    try {
      int acciones = sagas.procesarVencimientos();
      if (acciones > 0) {
        LOG.info("Reconciled {} overdue upload sagas", acciones);
      }
    } catch (RuntimeException error) {
      LOG.warn("Could not reconcile overdue upload sagas: {}", error.getMessage());
    }
  }
}
