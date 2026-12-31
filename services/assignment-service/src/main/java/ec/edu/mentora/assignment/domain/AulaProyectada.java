package ec.edu.mentora.assignment.domain;

import java.util.UUID;

/** Local projection of a classroom and its titular teacher, built from {@code mp.aul.aula.v1}. */
public record AulaProyectada(UUID aulaId, UUID docenteId, String nombre, String estado) {

  public AulaProyectada {
    if (aulaId == null || docenteId == null || nombre == null || estado == null) {
      throw new IllegalArgumentException("A classroom projection requires id, teacher and state");
    }
  }

  public boolean esTitular(UUID actorId) {
    return docenteId.equals(actorId);
  }

  public boolean estaCerrada() {
    return "ARCHIVADA".equals(estado);
  }
}
