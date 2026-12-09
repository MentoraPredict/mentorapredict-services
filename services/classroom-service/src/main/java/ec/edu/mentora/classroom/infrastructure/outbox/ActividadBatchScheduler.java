package ec.edu.mentora.classroom.infrastructure.outbox;

import ec.edu.mentora.classroom.application.LoteActividadService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the hourly activity batch only when an operator turns it on. */
@Component
@ConditionalOnProperty(name = "mentora.activity.batch-enabled", havingValue = "true")
class ActividadBatchScheduler {

  private final LoteActividadService lote;

  ActividadBatchScheduler(LoteActividadService lote) {
    this.lote = lote;
  }

  @Scheduled(fixedDelayString = "${mentora.activity.batch-delay-ms:3600000}")
  void publicarPendientes() {
    lote.publicarAhora();
  }
}
