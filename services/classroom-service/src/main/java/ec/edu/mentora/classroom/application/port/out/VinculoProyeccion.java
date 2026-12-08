package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.evento.VinculoActualizado;

/** Output port of the representative link projection. */
public interface VinculoProyeccion {

  /** Stores the link only when its business time is newer than the stored one. */
  void guardar(VinculoActualizado vinculo);
}
