package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.PersonaActualizada;
import ec.edu.mentora.classroom.application.port.out.PersonaProyeccion;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Projects the minimum person data used by a classroom. */
@Component
public class ProyectarPersona {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarPersona.class);

  private final RegistroEventos registro;
  private final PersonaProyeccion proyeccion;

  public ProyectarPersona(RegistroEventos registro, PersonaProyeccion proyeccion) {
    this.registro = registro;
    this.proyeccion = proyeccion;
  }

  /** Applies the event once; a redelivery is ignored. */
  public boolean aplicar(EventoCabecera cabecera, PersonaActualizada evento) {
    if (!registro.registrar(cabecera, ConsumidorAul.PERSONA)) {
      LOG.debug(
          "Persona duplicada ignorada eventId={} correlationId={}",
          cabecera.id(),
          cabecera.correlationId());
      return false;
    }
    proyeccion.guardar(
        new PersonaProyectada(evento.personaId(), evento.nombreVisible(), evento.version()));
    LOG.info(
        "Persona proyectada eventId={} correlationId={} personaId={} version={}",
        cabecera.id(),
        cabecera.correlationId(),
        evento.personaId(),
        evento.version());
    return true;
  }
}
