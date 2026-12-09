package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.ActividadAulaService;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.classroom.interfaces.rest.api.ActividadApi;
import ec.edu.mentora.classroom.interfaces.rest.model.ActividadHoraResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistrarActividadRequest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the hourly activity of a classroom. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
class ActividadController implements ActividadApi {

  private final ActividadAulaService actividad;
  private final ActorProvider actores;

  ActividadController(ActividadAulaService actividad, ActorProvider actores) {
    this.actividad = actividad;
    this.actores = actores;
  }

  @Override
  public ResponseEntity<List<ActividadHoraResponse>> listarActividadDelAula(
      UUID aulaId, @Nullable OffsetDateTime desde, @Nullable OffsetDateTime hasta) {
    Actor actor = actores.actual();
    List<ActividadHoraResponse> respuesta =
        actividad.listar(aulaId, instante(desde), instante(hasta), actor).stream()
            .map(ContenidoResponses::actividad)
            .toList();
    return ResponseEntity.ok(respuesta);
  }

  @Override
  public ResponseEntity<ActividadHoraResponse> registrarActividad(
      UUID aulaId, RegistrarActividadRequest peticion) {
    Actor actor = actores.actual();
    ContadoresActividad delta =
        new ContadoresActividad(
            valor(peticion.getAccesos()),
            valor(peticion.getEntregasATiempo()),
            valor(peticion.getEntregasTardias()),
            valor(peticion.getParticipaciones()),
            valor(peticion.getMinutosActividad()));
    return ResponseEntity.ok(
        ContenidoResponses.actividad(actividad.registrar(aulaId, delta, actor)));
  }

  private static int valor(@Nullable Integer contador) {
    return contador == null ? 0 : contador;
  }

  private static @Nullable Instant instante(@Nullable OffsetDateTime valor) {
    return valor == null ? null : valor.toInstant();
  }
}
