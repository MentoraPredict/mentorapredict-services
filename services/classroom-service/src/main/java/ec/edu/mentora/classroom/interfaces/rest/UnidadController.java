package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.ResultadoUnidad;
import ec.edu.mentora.classroom.application.UnidadService;
import ec.edu.mentora.classroom.application.port.in.PublicarUnidadCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.interfaces.rest.api.UnidadesApi;
import ec.edu.mentora.classroom.interfaces.rest.model.PublicarUnidadRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.UnidadResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the units of a classroom. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class UnidadController implements UnidadesApi {

  private final UnidadService unidades;
  private final ActorProvider actores;

  UnidadController(UnidadService unidades, ActorProvider actores) {
    this.unidades = unidades;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<List<UnidadResponse>> listarUnidades(UUID aulaId) {
    Actor actor = actores.actual();
    List<UnidadResponse> respuesta =
        unidades.listar(aulaId, actor).stream().map(ContenidoResponses::unidad).toList();
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<UnidadResponse> publicarUnidad(
      UUID aulaId, String idempotencyKey, PublicarUnidadRequest peticion) {
    Actor actor = actores.actual();
    PublicarUnidadCommand comando =
        new PublicarUnidadCommand(
            peticion.getTitulo(),
            peticion.getDescripcion(),
            peticion.getOrden(),
            peticion.getIniciaEn(),
            peticion.getTerminaEn());
    ResultadoUnidad resultado = unidades.publicar(aulaId, comando, idempotencyKey, actor);
    HttpStatus estado = resultado.creada() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(ContenidoResponses.unidad(resultado.unidad()));
  }
}
