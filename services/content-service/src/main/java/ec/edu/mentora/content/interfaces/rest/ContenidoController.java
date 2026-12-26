package ec.edu.mentora.content.interfaces.rest;

import ec.edu.mentora.content.application.ActualizarContenidoCommand;
import ec.edu.mentora.content.application.ContenidoService;
import ec.edu.mentora.content.application.CrearContenidoCommand;
import ec.edu.mentora.content.application.ResultadoContenido;
import ec.edu.mentora.content.application.port.out.ActorProvider;
import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.interfaces.rest.api.ContenidosApi;
import ec.edu.mentora.content.interfaces.rest.model.ActualizarContenidoRequest;
import ec.edu.mentora.content.interfaces.rest.model.ContenidoResponse;
import ec.edu.mentora.content.interfaces.rest.model.CrearContenidoRequest;
import ec.edu.mentora.content.interfaces.rest.model.EstadoContenido;
import ec.edu.mentora.content.interfaces.rest.model.ListaContenidosResponse;
import ec.edu.mentora.content.interfaces.rest.model.TipoContenido;
import java.net.URI;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the CNT contents. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class ContenidoController implements ContenidosApi {

  private final ContenidoService contenidos;
  private final ActorProvider actores;

  ContenidoController(ContenidoService contenidos, ActorProvider actores) {
    this.contenidos = contenidos;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<ListaContenidosResponse> listarContenidos(
      @Nullable UUID aulaId,
      @Nullable UUID unidadId,
      @Nullable EstadoContenido estado,
      @Nullable TipoContenido tipo) {
    Actor actor = actores.actual();
    var filtrados =
        contenidos.listar(
            aulaId,
            unidadId,
            estado == null
                ? null
                : ec.edu.mentora.content.domain.EstadoContenido.valueOf(estado.name()),
            tipo == null ? null : ec.edu.mentora.content.domain.TipoContenido.valueOf(tipo.name()),
            actor);
    ListaContenidosResponse respuesta =
        new ListaContenidosResponse()
            .items(filtrados.stream().map(ContenidoRestMapper::respuesta).toList());
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<ContenidoResponse> crearContenido(
      String idempotencyKey, CrearContenidoRequest peticion) {
    Actor actor = actores.actual();
    CrearContenidoCommand comando =
        new CrearContenidoCommand(
            peticion.getAulaId(),
            peticion.getUnidadId(),
            peticion.getTitulo(),
            peticion.getDescripcion(),
            ContenidoRestMapper.tipo(peticion.getTipo()),
            peticion.getContenidoTexto(),
            texto(peticion.getUrl()),
            peticion.getArchivoId());
    ResultadoContenido resultado = contenidos.crear(comando, idempotencyKey, actor);
    HttpStatus estado = resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(ContenidoRestMapper.respuesta(resultado.contenido()));
  }

  @Override
  public ResponseEntity<ContenidoResponse> obtenerContenido(UUID contenidoId) {
    Actor actor = actores.actual();
    return ResponseEntity.ok(ContenidoRestMapper.respuesta(contenidos.obtener(contenidoId, actor)));
  }

  @Override
  public ResponseEntity<ContenidoResponse> actualizarContenido(
      UUID contenidoId, String ifMatch, ActualizarContenidoRequest peticion) {
    Actor actor = actores.actual();
    long version = ContenidoRestMapper.versionIfMatch(ifMatch);
    ActualizarContenidoCommand comando =
        new ActualizarContenidoCommand(
            peticion.getTitulo(),
            peticion.getDescripcion(),
            peticion.getContenidoTexto(),
            texto(peticion.getUrl()),
            peticion.getArchivoId());
    var actualizado = contenidos.actualizar(contenidoId, comando, version, actor);
    return ResponseEntity.ok()
        .eTag("\"" + actualizado.version() + "\"")
        .body(ContenidoRestMapper.respuesta(actualizado));
  }

  private static @Nullable String texto(@Nullable URI url) {
    return url == null ? null : url.toString();
  }
}
