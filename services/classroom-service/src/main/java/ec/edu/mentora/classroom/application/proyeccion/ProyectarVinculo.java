package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.VinculoActualizado;
import ec.edu.mentora.classroom.application.evento.VinculoRepresentanteCreado;
import ec.edu.mentora.classroom.application.evento.VinculoRepresentanteRevocado;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import ec.edu.mentora.classroom.application.port.out.VinculoProyeccion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Projects the representative link between a person and a student. */
@Component
public class ProyectarVinculo {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarVinculo.class);

  private final RegistroEventos registro;
  private final VinculoProyeccion proyeccion;

  public ProyectarVinculo(RegistroEventos registro, VinculoProyeccion proyeccion) {
    this.registro = registro;
    this.proyeccion = proyeccion;
  }

  public boolean crear(EventoCabecera cabecera, VinculoRepresentanteCreado evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.guardar(
        new VinculoActualizado(
            evento.vinculoId(),
            evento.representanteId(),
            evento.estudianteId(),
            evento.tipoRelacion(),
            true,
            cabecera.ocurridoEn()));
    registrarLog(cabecera, evento.vinculoId(), true);
    return true;
  }

  public boolean revocar(EventoCabecera cabecera, VinculoRepresentanteRevocado evento) {
    if (!registrar(cabecera)) {
      return false;
    }
    proyeccion.guardar(
        new VinculoActualizado(
            evento.vinculoId(),
            evento.representanteId(),
            evento.estudianteId(),
            null,
            false,
            cabecera.ocurridoEn()));
    registrarLog(cabecera, evento.vinculoId(), false);
    return true;
  }

  private boolean registrar(EventoCabecera cabecera) {
    if (registro.registrar(cabecera, ConsumidorAul.PERSONA)) {
      return true;
    }
    LOG.debug(
        "Vinculo duplicado ignorado eventId={} correlationId={}",
        cabecera.id(),
        cabecera.correlationId());
    return false;
  }

  private static void registrarLog(
      EventoCabecera cabecera, java.util.UUID vinculoId, boolean vigente) {
    LOG.info(
        "Vinculo proyectado eventId={} correlationId={} vinculoId={} vigente={}",
        cabecera.id(),
        cabecera.correlationId(),
        vinculoId,
        vigente);
  }
}
