package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.proyeccion.HorarioProyectado;

/** Output port of the schedule projection. */
public interface HorarioProyeccion {

  /** Stores a published version of the schedule. Repeating a version is a no-op. */
  void guardar(HorarioProyectado horario);
}
