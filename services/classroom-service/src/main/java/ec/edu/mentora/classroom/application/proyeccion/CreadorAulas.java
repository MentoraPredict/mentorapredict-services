package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.EventosAula;
import ec.edu.mentora.classroom.application.evento.AsignacionDocente;
import ec.edu.mentora.classroom.application.evento.DistributivoPublicado;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.DocenteProyeccion;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.classroom.domain.RolMiembro;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Creates one classroom per subject of a published distribution.
 *
 * <p>The classroom identifier is derived from the school year, the section and the subject, so the
 * same distribution always produces the same classrooms and a replay never duplicates them. Only a
 * classroom that this call inserted produces {@code AulaCreada}; a replay or a repeated
 * distribution updates the existing row without a second event.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Component
public class CreadorAulas {

  private final AulaProyeccion aulas;
  private final DocenteProyeccion docentes;
  private final MiembroProyeccion miembros;
  private final EventoOutboxPort outbox;
  private final EventosAula eventos;
  private final ClockProvider reloj;

  public CreadorAulas(
      AulaProyeccion aulas,
      DocenteProyeccion docentes,
      MiembroProyeccion miembros,
      EventoOutboxPort outbox,
      EventosAula eventos,
      ClockProvider reloj) {
    this.aulas = aulas;
    this.docentes = docentes;
    this.miembros = miembros;
    this.outbox = outbox;
    this.eventos = eventos;
    this.reloj = reloj;
  }

  /** Creates or updates the classrooms and assigns the titular teacher of each one. */
  public List<UUID> crear(DistributivoPublicado evento) {
    String paraleloNombre = nombreParalelo(evento);
    List<UUID> ids = new ArrayList<>(evento.asignaciones().size());
    for (AsignacionDocente asignacion : evento.asignaciones()) {
      UUID propuesto = identificador(evento, asignacion);
      String nombre = asignacion.asignaturaNombre() + " " + paraleloNombre;
      String codigo = "AUL-" + propuesto;
      AulaProyeccion.Resultado resultado =
          aulas.crear(
              new AulaDistribuida(
                  propuesto,
                  evento.anioLectivo(),
                  evento.paraleloId(),
                  asignacion.asignaturaId(),
                  asignacion.docenteId(),
                  nombre,
                  codigo));
      UUID id = resultado.id();
      if (resultado.creada()) {
        publicarCreada(evento, asignacion, id, nombre, codigo);
      }
      docentes.asignarTitular(id, asignacion.docenteId());
      miembros.activar(id, asignacion.docenteId(), RolMiembro.DOCENTE, null);
      ids.add(id);
    }
    return ids;
  }

  private void publicarCreada(
      DistributivoPublicado evento,
      AsignacionDocente asignacion,
      UUID id,
      String nombre,
      String codigo) {
    Instant ahora = reloj.clock().instant();
    Aula aula =
        new Aula(
            id,
            evento.anioLectivo(),
            evento.paraleloId(),
            asignacion.asignaturaId(),
            asignacion.docenteId(),
            nombre,
            codigo,
            EstadoAula.ACTIVA,
            ahora,
            ahora);
    outbox.guardar(eventos.aulaCreada(TenantContext.require(), aula));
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
