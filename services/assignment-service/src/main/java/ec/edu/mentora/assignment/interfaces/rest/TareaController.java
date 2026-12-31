package ec.edu.mentora.assignment.interfaces.rest;

import ec.edu.mentora.assignment.application.ActualizarTareaCommand;
import ec.edu.mentora.assignment.application.CrearTareaCommand;
import ec.edu.mentora.assignment.application.ResultadoTarea;
import ec.edu.mentora.assignment.application.TareaService;
import ec.edu.mentora.assignment.application.port.out.ActorProvider;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ZonaHorariaProvider;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.assignment.domain.ZonaHorariaInstitucion;
import ec.edu.mentora.assignment.interfaces.rest.api.TareasApi;
import ec.edu.mentora.assignment.interfaces.rest.model.ActualizarTareaRequest;
import ec.edu.mentora.assignment.interfaces.rest.model.CrearTareaRequest;
import ec.edu.mentora.assignment.interfaces.rest.model.EstadoTarea;
import ec.edu.mentora.assignment.interfaces.rest.model.ListaTareasResponse;
import ec.edu.mentora.assignment.interfaces.rest.model.TareaResponse;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the ASG assignments. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class TareaController implements TareasApi {

  private final TareaService tareas;
  private final ActorProvider actores;
  private final ZonaHorariaProvider zonas;
  private final ClockProvider reloj;

  TareaController(
      TareaService tareas, ActorProvider actores, ZonaHorariaProvider zonas, ClockProvider reloj) {
    this.tareas = tareas;
    this.actores = actores;
    this.zonas = zonas;
    this.reloj = reloj;
  }

  @Override
  public ResponseEntity<ListaTareasResponse> listarTareas(
      UUID aulaId, @Nullable UUID unidadId, @Nullable EstadoTarea estado) {
    Actor actor = actores.actual();
    ec.edu.mentora.assignment.domain.EstadoTarea filtro =
        estado == null ? null : ec.edu.mentora.assignment.domain.EstadoTarea.valueOf(estado.name());
    var lista = tareas.listar(aulaId, unidadId, filtro, actor);
    Instant ahora = reloj.clock().instant();
    ZonaHorariaInstitucion zona = zonas.actual();
    ListaTareasResponse respuesta =
        new ListaTareasResponse()
            .items(
                lista.stream()
                    .map(tarea -> TareaRestMapper.respuesta(tarea, zona, ahora))
                    .toList());
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<TareaResponse> crearTarea(
      UUID aulaId, CrearTareaRequest peticion, @Nullable String idempotencyKey) {
    Actor actor = actores.actual();
    CrearTareaCommand comando =
        new CrearTareaCommand(
            aulaId,
            peticion.getUnidadId(),
            peticion.getTitulo(),
            peticion.getDescripcion(),
            TareaRestMapper.decimal(peticion.getPuntajeMaximo(), "puntajeMaximo"),
            peticion.getVenceEn().toInstant(),
            Boolean.TRUE.equals(peticion.getPermiteEntregaTardia()),
            Boolean.TRUE.equals(peticion.getBorrador()),
            TareaRestMapper.criterios(peticion.getRubrica()));
    ResultadoTarea resultado = tareas.crear(comando, idempotencyKey, actor);
    HttpStatus estado = resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado)
        .eTag(etag(resultado.tarea()))
        .body(respuesta(resultado.tarea()));
  }

  @Override
  public ResponseEntity<TareaResponse> obtenerTarea(UUID tareaId) {
    Actor actor = actores.actual();
    Tarea tarea = tareas.obtener(tareaId, actor);
    return ResponseEntity.ok().eTag(etag(tarea)).body(respuesta(tarea));
  }

  @Override
  public ResponseEntity<TareaResponse> actualizarTarea(
      UUID tareaId, String ifMatch, ActualizarTareaRequest peticion) {
    Actor actor = actores.actual();
    long version = TareaRestMapper.versionIfMatch(ifMatch);
    ActualizarTareaCommand comando =
        new ActualizarTareaCommand(
            peticion.getTitulo(),
            peticion.getDescripcion(),
            peticion.getPuntajeMaximo() == null
                ? null
                : TareaRestMapper.decimal(peticion.getPuntajeMaximo(), "puntajeMaximo"),
            peticion.getVenceEn() == null ? null : peticion.getVenceEn().toInstant(),
            peticion.getPermiteEntregaTardia(),
            TareaRestMapper.criterios(peticion.getRubrica()));
    Tarea actualizada = tareas.actualizar(tareaId, comando, version, actor);
    return ResponseEntity.ok().eTag(etag(actualizada)).body(respuesta(actualizada));
  }

  @Override
  public ResponseEntity<TareaResponse> publicarTarea(
      UUID tareaId, String ifMatch, @Nullable String idempotencyKey) {
    Actor actor = actores.actual();
    long version = TareaRestMapper.versionIfMatch(ifMatch);
    ResultadoTarea resultado = tareas.publicar(tareaId, version, idempotencyKey, actor);
    return ResponseEntity.ok().eTag(etag(resultado.tarea())).body(respuesta(resultado.tarea()));
  }

  private TareaResponse respuesta(Tarea tarea) {
    return TareaRestMapper.respuesta(tarea, zonas.actual(), reloj.clock().instant());
  }

  private static String etag(Tarea tarea) {
    return "\"" + tarea.version() + "\"";
  }
}
