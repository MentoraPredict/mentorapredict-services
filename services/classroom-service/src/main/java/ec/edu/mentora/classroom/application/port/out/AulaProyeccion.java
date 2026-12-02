package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.proyeccion.AulaDistribuida;
import ec.edu.mentora.classroom.domain.EstadoAula;
import java.util.List;
import java.util.UUID;

/** Output port of the classroom projection built from the teaching distribution. */
public interface AulaProyeccion {

  /**
   * Creates the classroom of the distribution or updates it when it already exists.
   *
   * @return the identifier of the stored classroom
   */
  UUID crear(AulaDistribuida aula);

  /** Classrooms of a section. */
  List<UUID> listarPorParalelo(UUID paraleloId);

  /** Archives or reactivates every classroom of a school year. */
  void cambiarEstadoPorAnio(int anioLectivo, EstadoAula estado);
}
