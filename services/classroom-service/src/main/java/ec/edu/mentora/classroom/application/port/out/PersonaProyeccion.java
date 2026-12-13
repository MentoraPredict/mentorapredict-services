package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.proyeccion.PersonaProyectada;

/** Output port of the local person projection. */
public interface PersonaProyeccion {

  /** Stores the name only when the version is newer than the stored one. */
  void guardar(PersonaProyectada persona);
}
