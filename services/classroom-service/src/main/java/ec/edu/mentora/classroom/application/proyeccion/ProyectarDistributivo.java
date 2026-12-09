package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.DistributivoPublicado;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.port.out.MatriculaProyeccion;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import ec.edu.mentora.classroom.domain.RolMiembro;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Turns a published teaching distribution into classrooms and their members. */
@Component
public class ProyectarDistributivo {

  private static final Logger LOG = LoggerFactory.getLogger(ProyectarDistributivo.class);

  private final RegistroEventos registro;
  private final CreadorAulas creador;
  private final MatriculaProyeccion matriculas;
  private final MiembroProyeccion miembros;

  public ProyectarDistributivo(
      RegistroEventos registro,
      CreadorAulas creador,
      MatriculaProyeccion matriculas,
      MiembroProyeccion miembros) {
    this.registro = registro;
    this.creador = creador;
    this.matriculas = matriculas;
    this.miembros = miembros;
  }

  /** Applies the distribution once; the classrooms survive a later replay. */
  public boolean aplicar(EventoCabecera cabecera, DistributivoPublicado evento) {
    if (!registro.registrar(cabecera, ConsumidorAul.DISTRIBUTIVO)) {
      LOG.debug(
          "Distributivo duplicado ignorado eventId={} correlationId={}",
          cabecera.id(),
          cabecera.correlationId());
      return false;
    }
    List<UUID> aulaIds = creador.crear(evento);
    List<EstudianteConfirmado> estudiantes = matriculas.confirmados(evento.paraleloId());
    for (UUID aulaId : aulaIds) {
      for (EstudianteConfirmado estudiante : estudiantes) {
        miembros.activar(
            aulaId, estudiante.estudianteId(), RolMiembro.ESTUDIANTE, estudiante.nombreVisible());
      }
    }
    LOG.info(
        "Distributivo proyectado eventId={} correlationId={} paraleloId={} aulas={} estudiantes={}",
        cabecera.id(),
        cabecera.correlationId(),
        evento.paraleloId(),
        aulaIds.size(),
        estudiantes.size());
    return true;
  }
}
