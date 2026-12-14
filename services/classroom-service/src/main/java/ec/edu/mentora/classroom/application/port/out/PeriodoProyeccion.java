package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.proyeccion.PeriodoProyectado;

/** Output port of the academic period projection. */
public interface PeriodoProyeccion {

  /** Stores the period only when its business time is newer than the stored one. */
  void guardar(PeriodoProyectado periodo);
}
