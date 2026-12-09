package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.ActividadHoraRepository;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.domain.ActividadHora;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes one closed activity bucket.
 *
 * <p>The outbox row and the publication mark commit together, so a broker failure leaves the bucket
 * pending and the next batch retries it without producing a second event.
 */
@Service
public class PublicadorActividad {

  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final ActividadHoraRepository actividad;

  public PublicadorActividad(
      EventoOutboxPort outbox, EventosContenido eventos, ActividadHoraRepository actividad) {
    this.outbox = outbox;
    this.eventos = eventos;
    this.actividad = actividad;
  }

  /** Writes the event of the bucket and marks it as published in the same transaction. */
  @Transactional
  public void publicar(UUID tenantId, ActividadHora bucket) {
    outbox.guardar(eventos.actividadRegistrada(tenantId, bucket));
    actividad.marcarPublicada(bucket.aulaId(), bucket.hora());
  }
}
