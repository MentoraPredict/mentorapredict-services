package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.MiembroAulaService;
import ec.edu.mentora.classroom.application.ResultadoMiembro;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.interfaces.rest.api.MiembrosApi;
import ec.edu.mentora.classroom.interfaces.rest.model.MatricularEstudianteRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.MiembroAulaResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the classroom membership use cases. */
@RestController
class MiembroController implements MiembrosApi {

  private final MiembroAulaService miembros;
  private final ActorProvider actores;

  MiembroController(MiembroAulaService miembros, ActorProvider actores) {
    this.miembros = miembros;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<List<MiembroAulaResponse>> listarMiembros(UUID aulaId) {
    Actor actor = actores.actual();
    List<MiembroAulaResponse> respuesta =
        miembros.listar(aulaId, actor).stream().map(AulaResponses::miembro).toList();
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<MiembroAulaResponse> matricularEstudiante(
      UUID aulaId, MatricularEstudianteRequest peticion) {
    Actor actor = actores.actual();
    ResultadoMiembro resultado =
        miembros.matricular(aulaId, peticion.getEstudianteId(), peticion.getNombreVisible(), actor);
    HttpStatus estado = resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(estado).body(AulaResponses.miembro(resultado.miembro()));
  }

  @Override
  public ResponseEntity<MiembroAulaResponse> retirarEstudiante(UUID aulaId, UUID estudianteId) {
    Actor actor = actores.actual();
    return ResponseEntity.ok(AulaResponses.miembro(miembros.retirar(aulaId, estudianteId, actor)));
  }
}
