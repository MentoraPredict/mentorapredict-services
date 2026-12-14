package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.AnuncioService;
import ec.edu.mentora.classroom.application.ResultadoAnuncio;
import ec.edu.mentora.classroom.application.port.in.PublicarAnuncioCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.interfaces.rest.api.AnunciosApi;
import ec.edu.mentora.classroom.interfaces.rest.model.AnuncioResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PublicarAnuncioRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the announcements of a classroom. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class AnuncioController implements AnunciosApi {

  private final AnuncioService anuncios;
  private final ActorProvider actores;

  AnuncioController(AnuncioService anuncios, ActorProvider actores) {
    this.anuncios = anuncios;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<List<AnuncioResponse>> listarAnuncios(UUID aulaId) {
    Actor actor = actores.actual();
    List<AnuncioResponse> respuesta =
        anuncios.listar(aulaId, actor).stream().map(ContenidoResponses::anuncio).toList();
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<AnuncioResponse> publicarAnuncio(
      UUID aulaId, String idempotencyKey, PublicarAnuncioRequest peticion) {
    Actor actor = actores.actual();
    PublicarAnuncioCommand comando =
        new PublicarAnuncioCommand(
            peticion.getTitulo(),
            peticion.getContenido(),
            Boolean.TRUE.equals(peticion.getFijado()));
    ResultadoAnuncio resultado = anuncios.publicar(aulaId, comando, idempotencyKey, actor);
    HttpStatus estado = resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(ContenidoResponses.anuncio(resultado.anuncio()));
  }
}
