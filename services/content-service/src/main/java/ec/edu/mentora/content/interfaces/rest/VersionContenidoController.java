package ec.edu.mentora.content.interfaces.rest;

import ec.edu.mentora.content.application.PublicarVersionCommand;
import ec.edu.mentora.content.application.ResultadoVersion;
import ec.edu.mentora.content.application.VersionContenidoService;
import ec.edu.mentora.content.application.port.out.ActorProvider;
import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.interfaces.rest.api.VersionesApi;
import ec.edu.mentora.content.interfaces.rest.model.ListaVersionesResponse;
import ec.edu.mentora.content.interfaces.rest.model.PublicarVersionRequest;
import ec.edu.mentora.content.interfaces.rest.model.VersionContenidoResponse;
import java.net.URI;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the immutable content versions. */
@RestController
class VersionContenidoController implements VersionesApi {

  private final VersionContenidoService versiones;
  private final ActorProvider actores;

  VersionContenidoController(VersionContenidoService versiones, ActorProvider actores) {
    this.versiones = versiones;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<ListaVersionesResponse> listarVersiones(UUID contenidoId) {
    Actor actor = actores.actual();
    var historial =
        versiones.listar(contenidoId, actor).stream().map(ContenidoRestMapper::version).toList();
    return ResponseEntity.ok(new ListaVersionesResponse(contenidoId, historial));
  }

  @Override
  public ResponseEntity<VersionContenidoResponse> publicarVersion(
      UUID contenidoId,
      String idempotencyKey,
      String ifMatch,
      @Nullable PublicarVersionRequest peticion) {
    Actor actor = actores.actual();
    long version = ContenidoRestMapper.versionIfMatch(ifMatch);
    PublicarVersionCommand comando =
        peticion == null
            ? null
            : new PublicarVersionCommand(
                peticion.getContenidoTexto(), texto(peticion.getUrl()), peticion.getArchivoId());
    ResultadoVersion resultado =
        versiones.publicar(contenidoId, comando, idempotencyKey, version, actor);
    HttpStatus estado = resultado.creada() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(ContenidoRestMapper.version(resultado.version()));
  }

  private static @Nullable String texto(@Nullable URI url) {
    return url == null ? null : url.toString();
  }
}
