package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ProyeccionRepository;
import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.domain.AulaProyectada;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.UnidadProyectada;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Authorization and visibility rules of CNT.
 *
 * <p>Only the owning classroom teacher (resolved through the AUL projections) can create, edit,
 * publish or version content. Any other actor, including students and representatives, only sees
 * PUBLICADO contents whose file reference, when present, is released by file-service. Hidden
 * contents answer 404 so their existence does not leak.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
public class AccesoContenido {

  private final ProyeccionRepository proyecciones;
  private final ReferenciaArchivoRepository archivos;

  public AccesoContenido(ProyeccionRepository proyecciones, ReferenciaArchivoRepository archivos) {
    this.proyecciones = proyecciones;
    this.archivos = archivos;
  }

  /** Checks that the unit is projected and belongs to the requested classroom. */
  public UnidadProyectada exigirUnidadPublicada(UUID unidadId, UUID aulaId) {
    UnidadProyectada unidad =
        proyecciones
            .buscarUnidad(unidadId)
            .orElseThrow(
                () ->
                    new ValidationException(
                        "CNT-UNIDAD-NO-DISPONIBLE",
                        "The unit is not published or unknown: " + unidadId));
    if (!unidad.aulaId().equals(aulaId)) {
      throw new ValidationException(
          "CNT-UNIDAD-AULA", "The unit does not belong to the requested classroom");
    }
    return unidad;
  }

  /** Requires an authenticated DOCENTE that the classroom projection identifies as titular. */
  public AulaProyectada exigirDocenteTitular(Actor actor, UUID aulaId) {
    if (!actor.esDocente()) {
      throw new AccessDeniedException("Only the classroom teacher can manage content");
    }
    AulaProyectada aula =
        proyecciones
            .buscarAula(aulaId)
            .orElseThrow(
                () ->
                    new NotFoundException(
                        "CNT-AULA-NO-ENCONTRADA", "Classroom not found: " + aulaId));
    if (!aula.esTitular(actor.actorId())) {
      throw new AccessDeniedException(
          "Only the owning classroom teacher can manage content of classroom " + aulaId);
    }
    rechazarCerrada(aula);
    return aula;
  }

  /** Rejects content changes when the classroom projection is closed. */
  public void exigirAulaAbierta(UUID aulaId) {
    proyecciones.buscarAula(aulaId).ifPresent(AccesoContenido::rechazarCerrada);
  }

  /** True when the classroom projection is known and closed. */
  public boolean aulaCerrada(UUID aulaId) {
    return proyecciones.buscarAula(aulaId).map(AulaProyectada::estaCerrada).orElse(false);
  }

  private static void rechazarCerrada(AulaProyectada aula) {
    if (aula.estaCerrada()) {
      throw new ConflictException(
          "CNT-AULA-CERRADA", "A closed classroom rejects content changes: " + aula.aulaId());
    }
  }

  /** Requires the actor to own the classroom of an existing content. */
  public void exigirPropietario(Actor actor, Contenido contenido) {
    exigirDocenteTitular(actor, contenido.aulaId());
  }

  /** Rejects a file whose projected revision is quarantined, rejected or removed. */
  public void exigirArchivoNoBloqueado(UUID archivoId) {
    EstadoArchivo estado = estadoArchivo(archivoId);
    if (estado.bloqueaPublicacion()) {
      throw new ArchivoEnCuarentenaException(
          "The referenced file is not available for content use: " + archivoId);
    }
  }

  /** Requires the file to be released by the antivirus before a version can be published. */
  public void exigirArchivoLiberado(@Nullable UUID archivoId) {
    if (archivoId == null) {
      throw new ArchivoEnCuarentenaException("A file content requires a file reference");
    }
    EstadoArchivo estado = estadoArchivo(archivoId);
    if (!estado.liberado()) {
      throw new ArchivoEnCuarentenaException(
          "The referenced file is not released by the antivirus: " + archivoId);
    }
  }

  /** State of the file projection; unknown files are treated as pending review. */
  public EstadoArchivo estadoArchivo(@Nullable UUID archivoId) {
    if (archivoId == null) {
      return EstadoArchivo.PENDIENTE;
    }
    return archivos
        .buscar(archivoId)
        .map(referencia -> referencia.estado())
        .orElse(EstadoArchivo.PENDIENTE);
  }

  /** True when the actor is the owning teacher of the content's classroom. */
  public boolean esPropietario(Actor actor, Contenido contenido) {
    return esPropietario(actor, contenido.aulaId());
  }

  /** True when the actor is the owning teacher of the classroom. */
  public boolean esPropietario(Actor actor, UUID aulaId) {
    if (!actor.esDocente()) {
      return false;
    }
    return proyecciones
        .buscarAula(aulaId)
        .map(aula -> aula.esTitular(actor.actorId()))
        .orElse(false);
  }

  /** True when the actor can read the content in the current state. */
  public boolean puedeLeer(Actor actor, Contenido contenido) {
    if (esPropietario(actor, contenido.aulaId())) {
      return true;
    }
    return contenido.visibleParaNoGestor(estadoArchivo(contenido.archivoId()));
  }

  /** Loads the content for reading or fails with 404 when it is hidden from the actor. */
  public void exigirLectura(Actor actor, Contenido contenido) {
    if (!puedeLeer(actor, contenido)) {
      throw new NotFoundException("CNT-404", "Content not found: " + contenido.id());
    }
  }
}
