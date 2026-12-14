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
   * @return the stored identifier and whether this call created the row
   */
  Resultado crear(AulaDistribuida aula);

  /** Classrooms of a section. */
  List<UUID> listarPorParalelo(UUID paraleloId);

  /**
   * Archives or reactivates every classroom of a school year.
   *
   * @return the classrooms whose state actually changed
   */
  List<UUID> cambiarEstadoPorAnio(int anioLectivo, EstadoAula estado);

  /** Identifier of a stored classroom and whether the upsert inserted it. */
  record Resultado(UUID id, boolean creada) {
    public Resultado {
      if (id == null) {
        throw new IllegalArgumentException("A stored classroom requires its identifier");
      }
    }
  }
}
