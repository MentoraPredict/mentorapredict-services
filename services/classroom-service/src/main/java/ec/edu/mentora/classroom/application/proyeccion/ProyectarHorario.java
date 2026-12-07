package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.HorarioPublicado;
import ec.edu.mentora.classroom.application.port.out.HorarioProyeccion;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Projects the published versions of a section schedule. */
@Component
public class ProyectarHorario {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarHorario.class);

  private final RegistroEventos registro;
  private final HorarioProyeccion proyeccion;

  public ProyectarHorario(RegistroEventos registro, HorarioProyeccion proyeccion) {
    this.registro = registro;
    this.proyeccion = proyeccion;
  }

  public boolean aplicar(EventoCabecera cabecera, HorarioPublicado evento) {
    if (!registro.registrar(cabecera, ConsumidorAul.HORARIO)) {
      LOG.debug(
          "Horario duplicado ignorado eventId={} correlationId={}",
          cabecera.id(),
          cabecera.correlationId());
      return false;
    }
    proyeccion.guardar(
        new HorarioProyectado(evento.paraleloId(), evento.version(), evento.bloques()));
    LOG.info(
        "Horario proyectado eventId={} correlationId={} paraleloId={} version={}",
        cabecera.id(),
        cabecera.correlationId(),
        evento.paraleloId(),
        evento.version());
    return true;
  }
}
