package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.evento.CambioMatricula;
import ec.edu.mentora.classroom.application.evento.EstadoMatricula;
import ec.edu.mentora.classroom.application.proyeccion.EstudianteConfirmado;
import java.util.List;
import java.util.UUID;

/** Output port of the enrollment projection. */
public interface MatriculaProyeccion {

  /**
   * Stores the change unless an event with a newer business time is already stored.
   *
   * @return the state that is effective after the change, which may be the previously stored one
   */
  EstadoMatricula aplicar(CambioMatricula cambio);

  /** Students whose effective state in the section is confirmed. */
  List<EstudianteConfirmado> confirmados(UUID paraleloId);
}
