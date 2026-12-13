package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.CambioMatricula;
import ec.edu.mentora.classroom.application.evento.EstadoMatricula;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.MatriculaProyeccion;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import ec.edu.mentora.classroom.domain.RolMiembro;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Keeps the membership of the classrooms in sync with the effective enrollment state.
 *
 * <p>The enrollment row is projected first. The returned state, not the event, decides what to do,
 * so a late event can never undo a newer one.
 */
@Component
public class SincronizadorMatricula {

  private final MatriculaProyeccion matriculas;
  private final AulaProyeccion aulas;
  private final MiembroProyeccion miembros;

  public SincronizadorMatricula(
      MatriculaProyeccion matriculas, AulaProyeccion aulas, MiembroProyeccion miembros) {
    this.matriculas = matriculas;
    this.aulas = aulas;
    this.miembros = miembros;
  }

  /** Applies the change and updates every classroom of the section. */
  public EstadoMatricula aplicar(CambioMatricula cambio) {
    EstadoMatricula efectivo = matriculas.aplicar(cambio);
    List<UUID> aulaIds = aulas.listarPorParalelo(cambio.paraleloId());
    if (efectivo == EstadoMatricula.CONFIRMADA) {
      aulaIds.forEach(
          aulaId ->
              miembros.activar(
                  aulaId, cambio.estudianteId(), RolMiembro.ESTUDIANTE, cambio.nombreVisible()));
    } else {
      aulaIds.forEach(aulaId -> miembros.retirar(aulaId, cambio.estudianteId()));
    }
    return efectivo;
  }
}
