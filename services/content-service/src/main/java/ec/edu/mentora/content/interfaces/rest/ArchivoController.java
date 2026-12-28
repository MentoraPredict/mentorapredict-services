package ec.edu.mentora.content.interfaces.rest;

import ec.edu.mentora.content.application.EmitirEnlaceSubidaCommand;
import ec.edu.mentora.content.application.EnlaceSubidaService;
import ec.edu.mentora.content.application.ResultadoEnlaceSubida;
import ec.edu.mentora.content.application.SagaArchivoService;
import ec.edu.mentora.content.application.port.out.ActorProvider;
import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.interfaces.rest.api.ArchivosApi;
import ec.edu.mentora.content.interfaces.rest.model.EnlaceSubidaRequest;
import ec.edu.mentora.content.interfaces.rest.model.EnlaceSubidaResponse;
import ec.edu.mentora.content.interfaces.rest.model.ListaSagasPendientesResponse;
import ec.edu.mentora.content.interfaces.rest.model.SagaArchivoResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the signed upload links and the upload saga reconciliation. */
@RestController
class ArchivoController implements ArchivosApi {

  private final EnlaceSubidaService enlaces;
  private final SagaArchivoService sagas;
  private final ActorProvider actores;

  ArchivoController(EnlaceSubidaService enlaces, SagaArchivoService sagas, ActorProvider actores) {
    this.enlaces = enlaces;
    this.sagas = sagas;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<EnlaceSubidaResponse> emitirEnlaceSubida(
      UUID contenidoId, EnlaceSubidaRequest peticion) {
    Actor actor = actores.actual();
    EmitirEnlaceSubidaCommand comando =
        new EmitirEnlaceSubidaCommand(
            peticion.getTipoMime() == null ? "" : peticion.getTipoMime(),
            peticion.getTamanoBytes() == null ? 0L : peticion.getTamanoBytes(),
            peticion.getHashSha256() == null ? "" : peticion.getHashSha256());
    ResultadoEnlaceSubida resultado = enlaces.emitir(contenidoId, comando, actor);
    return ResponseEntity.status(HttpStatus.CREATED).body(ContenidoRestMapper.enlace(resultado));
  }

  @Override
  public ResponseEntity<ListaSagasPendientesResponse> listarSagasPendientes() {
    Actor actor = actores.actual();
    var items = sagas.listarPendientes(actor).stream().map(ContenidoRestMapper::saga).toList();
    return ResponseEntity.ok(new ListaSagasPendientesResponse(items));
  }

  @Override
  public ResponseEntity<SagaArchivoResponse> reprocesarSagaArchivo(UUID sagaId) {
    Actor actor = actores.actual();
    SagaArchivo saga = sagas.reprocesar(sagaId, actor);
    return ResponseEntity.ok(ContenidoRestMapper.saga(saga));
  }
}
