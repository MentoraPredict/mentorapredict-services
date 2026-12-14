package ec.edu.mentora.attendance.application.proyeccion;

import ec.edu.mentora.attendance.application.evento.AulaCerrada;
import ec.edu.mentora.attendance.application.evento.AulaCreada;
import ec.edu.mentora.attendance.application.evento.ConsumidorAtt;
import ec.edu.mentora.attendance.application.evento.EstudianteMatriculado;
import ec.edu.mentora.attendance.application.evento.EstudianteRetirado;
import ec.edu.mentora.attendance.application.evento.EventoCabecera;
import ec.edu.mentora.attendance.application.port.out.ProyeccionRelaciones;
import ec.edu.mentora.attendance.application.port.out.RegistroEventos;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Projects classroom creation, enrollment and withdrawal into the attendance relationships. */
@Component
public class ProyectarAula {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarAula.class);

  private final RegistroEventos registro;
  private final ProyeccionRelaciones proyeccion;

  public ProyectarAula(RegistroEventos registro, ProyeccionRelaciones proyeccion) {
    this.registro = registro;
    this.proyeccion = proyeccion;
  }

  public boolean crear(EventoCabecera cabecera, AulaCreada evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.docenteDeAula(
        evento.aulaId(), evento.docenteId(), Instant.ofEpochMilli(evento.creadaEn()));
    log(cabecera, "AulaCreada", evento.aulaId());
    return true;
  }

  public boolean matricular(EventoCabecera cabecera, EstudianteMatriculado evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.matricular(
        evento.aulaId(), evento.estudianteId(), Instant.ofEpochMilli(evento.matriculadoEn()));
    log(cabecera, "EstudianteMatriculado", evento.aulaId());
    return true;
  }

  public boolean retirar(EventoCabecera cabecera, EstudianteRetirado evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.retirar(
        evento.aulaId(), evento.estudianteId(), Instant.ofEpochMilli(evento.retiradoEn()));
    log(cabecera, "EstudianteRetirado", evento.aulaId());
    return true;
  }

  public boolean cerrar(EventoCabecera cabecera, AulaCerrada evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    // Closing a classroom does not remove its historical members; attendance stays readable.
    log(cabecera, "AulaCerrada", evento.aulaId());
    return true;
  }

  private boolean registrar(EventoCabecera cabecera) {
    if (registro.registrar(cabecera, ConsumidorAtt.AULA)) {
      return true;
    }
    LOG.debug("Attendance classroom event duplicated eventId={}", cabecera.id());
    return false;
  }

  private static void log(EventoCabecera cabecera, String tipo, UUID aulaId) {
    LOG.info(
        "{} projected eventId={} correlationId={} aulaId={}",
        tipo,
        cabecera.id(),
        cabecera.correlationId(),
        aulaId);
  }
}
