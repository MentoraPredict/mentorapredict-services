package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.ParaleloCreado;
import ec.edu.mentora.classroom.application.port.out.ParaleloProyeccion;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Projects the section that names the classrooms of a school year. */
@Component
public class ProyectarParalelo {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarParalelo.class);

  private final RegistroEventos registro;
  private final ParaleloProyeccion proyeccion;

  public ProyectarParalelo(RegistroEventos registro, ParaleloProyeccion proyeccion) {
    this.registro = registro;
    this.proyeccion = proyeccion;
  }

  public boolean aplicar(EventoCabecera cabecera, ParaleloCreado evento) {
    if (!registro.registrar(cabecera, ConsumidorAul.PARALELO)) {
      LOG.debug(
          "Paralelo duplicado ignorado eventId={} correlationId={}",
          cabecera.id(),
          cabecera.correlationId());
      return false;
    }
    proyeccion.guardar(
        new ParaleloProyectado(
            evento.paraleloId(),
            evento.anioId(),
            evento.anioLectivo(),
            evento.nombre(),
            evento.tutorId()));
    LOG.info(
        "Paralelo proyectado eventId={} correlationId={} paraleloId={}",
        cabecera.id(),
        cabecera.correlationId(),
        evento.paraleloId());
    return true;
  }
}
