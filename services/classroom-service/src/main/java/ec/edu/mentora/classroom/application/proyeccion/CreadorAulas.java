package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.AsignacionDocente;
import ec.edu.mentora.classroom.application.evento.DistributivoPublicado;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.DocenteProyeccion;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Creates one classroom per subject of a published distribution.
 *
 * <p>The classroom identifier is derived from the school year, the section and the subject, so the
 * same distribution always produces the same classrooms and a replay never duplicates them.
 */
@Component
public class CreadorAulas {

  private final AulaProyeccion aulas;
  private final DocenteProyeccion docentes;
  private final MiembroProyeccion miembros;

  public CreadorAulas(
      AulaProyeccion aulas, DocenteProyeccion docentes, MiembroProyeccion miembros) {
    this.aulas = aulas;
    this.docentes = docentes;
    this.miembros = miembros;
  }

  /** Creates or updates the classrooms and assigns the titular teacher of each one. */
  public List<UUID> crear(DistributivoPublicado evento) {
    String paraleloNombre = nombreParalelo(evento);
    List<UUID> ids = new ArrayList<>(evento.asignaciones().size());
    for (AsignacionDocente asignacion : evento.asignaciones()) {
      UUID propuesto = identificador(evento, asignacion);
      UUID id =
          aulas.crear(
              new AulaDistribuida(
                  propuesto,
                  evento.anioLectivo(),
                  evento.paraleloId(),
                  asignacion.asignaturaId(),
                  asignacion.docenteId(),
                  asignacion.asignaturaNombre() + " " + paraleloNombre,
                  "AUL-" + propuesto));
      docentes.asignarTitular(id, asignacion.docenteId());
      miembros.activar(id, asignacion.docenteId(), RolMiembro.DOCENTE, null);
      ids.add(id);
    }
    return ids;
  }

  private static String nombreParalelo(DistributivoPublicado evento) {
    String nombre = evento.paraleloNombre();
    return nombre == null || nombre.isBlank() ? "Paralelo" : nombre;
  }

  private static UUID identificador(DistributivoPublicado evento, AsignacionDocente asignacion) {
    String semilla =
        "aul:" + evento.anioLectivo() + ":" + evento.paraleloId() + ":" + asignacion.asignaturaId();
    return UUID.nameUUIDFromBytes(semilla.getBytes(StandardCharsets.UTF_8));
  }
}
