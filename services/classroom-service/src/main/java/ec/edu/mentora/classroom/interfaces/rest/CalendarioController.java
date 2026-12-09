package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.CalendarioAulaService;
import ec.edu.mentora.classroom.application.ResultadoCalendario;
import ec.edu.mentora.classroom.application.port.in.CrearActividadCalendarioCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.domain.TipoActividadCalendario;
import ec.edu.mentora.classroom.interfaces.rest.api.CalendarioApi;
import ec.edu.mentora.classroom.interfaces.rest.model.ActividadCalendarioResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.CrearActividadCalendarioRequest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the classroom calendar. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class CalendarioController implements CalendarioApi {

  private final CalendarioAulaService calendario;
  private final ActorProvider actores;

  CalendarioController(CalendarioAulaService calendario, ActorProvider actores) {
    this.calendario = calendario;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<ActividadCalendarioResponse> crearActividadCalendario(
      UUID aulaId, String idempotencyKey, CrearActividadCalendarioRequest peticion) {
    Actor actor = actores.actual();
    CrearActividadCalendarioCommand comando =
        new CrearActividadCalendarioCommand(
            peticion.getTitulo(),
            peticion.getDescripcion(),
            TipoActividadCalendario.valueOf(peticion.getTipo().name()),
            peticion.getInicioEn().toInstant(),
            peticion.getFinEn().toInstant(),
            Boolean.TRUE.equals(peticion.getTodoElDia()));
    ResultadoCalendario resultado = calendario.crear(aulaId, comando, idempotencyKey, actor);
    HttpStatus estado = resultado.creada() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(ContenidoResponses.calendario(resultado.actividad()));
  }

  @Override
  public ResponseEntity<List<ActividadCalendarioResponse>> listarCalendarioDeAula(
      UUID aulaId, @Nullable OffsetDateTime desde, @Nullable OffsetDateTime hasta) {
    Actor actor = actores.actual();
    List<ActividadCalendarioResponse> respuesta =
        calendario.listarDeAula(aulaId, instante(desde), instante(hasta), actor).stream()
            .map(ContenidoResponses::calendario)
            .toList();
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<List<ActividadCalendarioResponse>> listarCalendarioDelAula(
      @Nullable OffsetDateTime desde, @Nullable OffsetDateTime hasta) {
    Actor actor = actores.actual();
    List<ActividadCalendarioResponse> respuesta =
        calendario.listarDelActor(instante(desde), instante(hasta), actor).stream()
            .map(ContenidoResponses::calendario)
            .toList();
    return ResponseEntity.ok(respuesta);
  }

  private static @Nullable Instant instante(@Nullable OffsetDateTime valor) {
    return valor == null ? null : valor.toInstant();
  }
}
