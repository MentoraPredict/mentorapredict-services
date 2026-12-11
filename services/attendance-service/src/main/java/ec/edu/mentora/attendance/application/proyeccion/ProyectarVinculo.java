package ec.edu.mentora.attendance.application.proyeccion;

import ec.edu.mentora.attendance.application.evento.ConsumidorAtt;
import ec.edu.mentora.attendance.application.evento.EventoCabecera;
import ec.edu.mentora.attendance.application.evento.VinculoRepresentanteCreado;
import ec.edu.mentora.attendance.application.evento.VinculoRepresentanteRevocado;
import ec.edu.mentora.attendance.application.port.out.ProyeccionRelaciones;
import ec.edu.mentora.attendance.application.port.out.RegistroEventos;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Projects the representative link used by the attendance authorization. */
@Component
public class ProyectarVinculo {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarVinculo.class);

  private final RegistroEventos registro;
  private final ProyeccionRelaciones proyeccion;

  public ProyectarVinculo(RegistroEventos registro, ProyeccionRelaciones proyeccion) {
    this.registro = registro;
    this.proyeccion = proyeccion;
  }

  public boolean crear(EventoCabecera cabecera, VinculoRepresentanteCreado evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.vincular(
        evento.vinculoId(), evento.representanteId(), evento.estudianteId(), cabecera.ocurridoEn());
    log(cabecera, evento.vinculoId(), true);
    return true;
  }

  public boolean revocar(EventoCabecera cabecera, VinculoRepresentanteRevocado evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.revocarVinculo(
        evento.vinculoId(), evento.representanteId(), evento.estudianteId(), cabecera.ocurridoEn());
    log(cabecera, evento.vinculoId(), false);
    return true;
  }

  private boolean registrar(EventoCabecera cabecera) {
    if (registro.registrar(cabecera, ConsumidorAtt.PERSONA)) {
      return true;
    }
    LOG.debug("Attendance link event duplicated eventId={}", cabecera.id());
    return false;
  }

  private static void log(EventoCabecera cabecera, UUID vinculoId, boolean vigente) {
    LOG.info(
        "Link projected eventId={} correlationId={} vinculoId={} vigente={}",
        cabecera.id(),
        cabecera.correlationId(),
        vinculoId,
        vigente);
  }
}
