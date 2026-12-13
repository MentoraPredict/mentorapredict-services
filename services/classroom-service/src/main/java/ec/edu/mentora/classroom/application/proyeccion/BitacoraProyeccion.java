package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Common projection log lines.
 *
 * <p>Every line carries the {@code eventId} and the {@code correlationId} of the envelope, so an
 * operator can follow one event across services.
 */
@Component
public class BitacoraProyeccion {

  private static final Logger LOG = LoggerFactory.getLogger(BitacoraProyeccion.class);

  /** Records that a consumer already had the event in its inbox. */
  public void duplicado(String agregado, EventoCabecera cabecera) {
    LOG.debug(
        "{} duplicado ignorado eventId={} correlationId={}",
        agregado,
        cabecera.id(),
        cabecera.correlationId());
  }

  /** Records that the event changed the projection. */
  public void proyectado(EventoCabecera cabecera, String detalle) {
    LOG.info(
        "Proyeccion aplicada eventId={} correlationId={} {}",
        cabecera.id(),
        cabecera.correlationId(),
        detalle);
  }
}
