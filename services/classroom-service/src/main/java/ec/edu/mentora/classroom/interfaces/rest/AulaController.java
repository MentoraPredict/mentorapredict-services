package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.AulaService;
import ec.edu.mentora.classroom.application.ResultadoAula;
import ec.edu.mentora.classroom.application.port.in.CrearAulaCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.interfaces.rest.api.AulasApi;
import ec.edu.mentora.classroom.interfaces.rest.model.AulaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.CrearAulaRequest;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the classroom use cases. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class AulaController implements AulasApi {

  private final AulaService aulas;
  private final ActorProvider actores;

  AulaController(AulaService aulas, ActorProvider actores) {
    this.aulas = aulas;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<AulaResponse> crearAula(String idempotencyKey, CrearAulaRequest peticion) {
    Actor actor = actores.actual();
    CrearAulaCommand comando =
        new CrearAulaCommand(
            Objects.requireNonNull(peticion.getAnioLectivo(), "anioLectivo"),
            peticion.getParaleloId(),
            peticion.getAsignaturaId(),
            peticion.getDocenteId(),
            peticion.getNombre(),
            peticion.getCodigo());
    ResultadoAula resultado = aulas.crear(comando, idempotencyKey, actor);
    HttpStatus estado = resultado.creada() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(AulaResponses.aula(resultado.aula()));
  }

  @Override
  public ResponseEntity<List<AulaResponse>> listarAulas(@Nullable Integer anioLectivo) {
    Actor actor = actores.actual();
    List<AulaResponse> respuesta =
        aulas.listar(anioLectivo, actor).stream().map(AulaResponses::aula).toList();
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<AulaResponse> obtenerAula(UUID aulaId) {
    Actor actor = actores.actual();
    return ResponseEntity.ok(AulaResponses.aula(aulas.obtener(aulaId, actor)));
  }

  @Override
  public ResponseEntity<AulaResponse> cerrarAula(UUID aulaId) {
    Actor actor = actores.actual();
    return ResponseEntity.ok(AulaResponses.aula(aulas.cerrar(aulaId, actor)));
  }
}
