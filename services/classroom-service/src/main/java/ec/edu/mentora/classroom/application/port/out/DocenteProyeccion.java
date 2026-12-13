package ec.edu.mentora.classroom.application.port.out;

import java.util.UUID;

/** Output port of the classroom teacher projection. */
public interface DocenteProyeccion {

  /** Makes the teacher the only titular of the classroom, demoting any previous one. */
  void asignarTitular(UUID aulaId, UUID docenteId);
}
