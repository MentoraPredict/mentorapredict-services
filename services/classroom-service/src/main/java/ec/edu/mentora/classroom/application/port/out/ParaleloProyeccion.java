package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.proyeccion.ParaleloProyectado;

/** Output port of the section projection. */
public interface ParaleloProyeccion {

  /** Creates or updates the section of the current tenant. */
  void guardar(ParaleloProyectado paralelo);
}
