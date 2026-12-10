package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.asistencia.AbrirPaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota.TipoConsulta;
import ec.edu.mentora.classroom.application.asistencia.CorregirAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ItemSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistrarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.SincronizarAsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.AsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.BearerTokenProvider;
import ec.edu.mentora.classroom.interfaces.rest.api.AsistenciasApi;
import ec.edu.mentora.classroom.interfaces.rest.api.PasesDeListaApi;
import ec.edu.mentora.classroom.interfaces.rest.model.AbrirPaseDeListaRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.CorregirAsistenciaRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.EstadoAsistencia;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaAsistenciasResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaseDeListaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistrarAsistenciaRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistroAsistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.SincronizacionRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.SincronizacionResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public REST facade of attendance.
 *
 * <p>attendance-service owns the data and the authorization decisions; this adapter only forwards
 * the caller's validated token over the internal gRPC channel and translates the answer. No tenant
 * header or request field is forwarded.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@RestController
class AsistenciaController implements PasesDeListaApi, AsistenciasApi {

  private static final int PAGE_SIZE_POR_DEFECTO = 50;

  private final AsistenciaRemota asistencia;
  private final BearerTokenProvider tokens;

  AsistenciaController(AsistenciaRemota asistencia, BearerTokenProvider tokens) {
    this.asistencia = asistencia;
    this.tokens = tokens;
  }

  @Override
  public ResponseEntity<PaseDeListaResponse> abrirPaseDeLista(AbrirPaseDeListaRequest peticion) {
    PaseDeListaRemoto pase =
        asistencia.abrir(
            new AbrirPaseDeListaRemoto(peticion.getAulaId(), peticion.getFecha(), tokens.actual()));
    return ResponseEntity.status(HttpStatus.CREATED).body(AsistenciaResponses.pase(pase));
  }

  @Override
  public ResponseEntity<PaseDeListaResponse> obtenerPaseDeLista(UUID sesionId) {
    return ResponseEntity.ok(
        AsistenciaResponses.pase(asistencia.obtener(sesionId, tokens.actual())));
  }

  @Override
  public ResponseEntity<PaseDeListaResponse> cerrarPaseDeLista(UUID sesionId) {
    return ResponseEntity.ok(
        AsistenciaResponses.pase(asistencia.cerrar(sesionId, tokens.actual())));
  }

  @Override
  public ResponseEntity<RegistroAsistenciaResponse> registrarAsistencia(
      UUID sesionId, RegistrarAsistenciaRequest peticion, @Nullable String idempotencyKey) {
    RegistroAsistenciaRemoto registro =
        asistencia.registrar(
            new RegistrarAsistenciaRemota(
                sesionId,
                peticion.getEstudianteId(),
                peticion.getEstado().getValue(),
                instante(peticion.getDispositivoRegistradoEn()),
                peticion.getDispositivoOffsetMinutos(),
                idempotencyKey,
                tokens.actual()));
    return ResponseEntity.status(HttpStatus.CREATED).body(AsistenciaResponses.registro(registro));
  }

  @Override
  public ResponseEntity<RegistroAsistenciaResponse> obtenerAsistencia(UUID registroId) {
    return ResponseEntity.ok(
        AsistenciaResponses.registro(asistencia.obtenerRegistro(registroId, tokens.actual())));
  }

  @Override
  public ResponseEntity<RegistroAsistenciaResponse> corregirAsistencia(
      UUID registroId, CorregirAsistenciaRequest peticion) {
    RegistroAsistenciaRemoto registro =
        asistencia.corregir(
            new CorregirAsistenciaRemota(
                registroId,
                peticion.getEstado().getValue(),
                peticion.getVersionEsperada().longValue(),
                instante(peticion.getDispositivoRegistradoEn()),
                peticion.getDispositivoOffsetMinutos(),
                tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.registro(registro));
  }

  @Override
  public ResponseEntity<PaginaAsistenciasResponse> listarAsistenciasDePase(
      UUID sesionId,
      @Nullable EstadoAsistencia estado,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    PaginaAsistenciaRemota pagina =
        asistencia.consultar(
            new ConsultarAsistenciaRemota(
                TipoConsulta.SESION,
                sesionId,
                null,
                null,
                estado == null ? null : estado.getValue(),
                tamano(pageSize),
                pageToken,
                tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.pagina(pagina));
  }

  @Override
  public ResponseEntity<PaginaAsistenciasResponse> listarAsistenciasDeEstudiante(
      UUID estudianteId,
      LocalDate desde,
      LocalDate hasta,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    PaginaAsistenciaRemota pagina =
        asistencia.consultar(
            new ConsultarAsistenciaRemota(
                TipoConsulta.ESTUDIANTE,
                estudianteId,
                desde,
                hasta,
                null,
                tamano(pageSize),
                pageToken,
                tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.pagina(pagina));
  }

  @Override
  public ResponseEntity<PaginaAsistenciasResponse> listarAsistenciasDeParalelo(
      UUID aulaId,
      LocalDate desde,
      LocalDate hasta,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    PaginaAsistenciaRemota pagina =
        asistencia.consultar(
            new ConsultarAsistenciaRemota(
                TipoConsulta.AULA,
                aulaId,
                desde,
                hasta,
                null,
                tamano(pageSize),
                pageToken,
                tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.pagina(pagina));
  }

  @Override
  public ResponseEntity<SincronizacionResponse> sincronizarPaseDeLista(
      UUID sesionId, String idempotencyKey, SincronizacionRequest peticion) {
    ResultadoSincronizacionRemota resultado =
        asistencia.sincronizar(
            new SincronizarAsistenciaRemota(
                sesionId,
                idempotencyKey,
                peticion.getItems().stream().map(AsistenciaController::item).toList(),
                tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.sincronizacion(resultado));
  }

  private static ItemSincronizacionRemota item(
      ec.edu.mentora.classroom.interfaces.rest.model.ItemSincronizacionRequest item) {
    return new ItemSincronizacionRemota(
        item.getRegistroClienteId(),
        item.getEstudianteId(),
        item.getEstado().getValue(),
        instante(item.getDispositivoRegistradoEn()),
        item.getDispositivoOffsetMinutos());
  }

  private static int tamano(@Nullable Integer pageSize) {
    return pageSize == null ? PAGE_SIZE_POR_DEFECTO : pageSize;
  }

  @Nullable
  private static Instant instante(@Nullable OffsetDateTime valor) {
    return valor == null ? null : valor.toInstant();
  }
}
