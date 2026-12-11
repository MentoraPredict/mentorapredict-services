package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.AsistenciaRemotaException;
import ec.edu.mentora.classroom.application.AsistenciaRemotaException.Codigo;
import ec.edu.mentora.classroom.application.asistencia.ActualizarReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota.TipoConsulta;
import ec.edu.mentora.classroom.application.asistencia.ConsultarJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.CorregirAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.CrearJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.DecidirJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ItemSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistrarPaseDeListaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.SincronizarAsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.AsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.BearerTokenProvider;
import ec.edu.mentora.classroom.interfaces.rest.api.AsistenciasApi;
import ec.edu.mentora.classroom.interfaces.rest.api.JustificacionesApi;
import ec.edu.mentora.classroom.interfaces.rest.api.PasesDeListaApi;
import ec.edu.mentora.classroom.interfaces.rest.api.ReglasDeInasistenciaApi;
import ec.edu.mentora.classroom.interfaces.rest.api.ResumenesDeAsistenciaApi;
import ec.edu.mentora.classroom.interfaces.rest.model.ActualizarReglasInasistenciaRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.CorregirAsistenciaRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.CrearJustificacionRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.JustificacionEstado;
import ec.edu.mentora.classroom.interfaces.rest.model.JustificacionResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaAsistenciasResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaJustificacionesResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaResumenesResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaseDeListaDetalleResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaseRegistradoResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.RechazarJustificacionRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistrarPaseDeListaRequest;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistroAsistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.ReglasInasistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.ResumenAsistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.SincronizacionResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.SincronizarPaseDeListaRequest;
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
 * header or request field is forwarded, and the role is never filtered here: attendance-service
 * applies the fine-grained ABAC rules and answers 404 for objects outside the caller's reach.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@RestController
class AsistenciaController
    implements PasesDeListaApi,
        AsistenciasApi,
        JustificacionesApi,
        ReglasDeInasistenciaApi,
        ResumenesDeAsistenciaApi {

  private static final int PAGE_SIZE_POR_DEFECTO = 50;

  private final AsistenciaRemota asistencia;
  private final BearerTokenProvider tokens;

  AsistenciaController(AsistenciaRemota asistencia, BearerTokenProvider tokens) {
    this.asistencia = asistencia;
    this.tokens = tokens;
  }

  @Override
  public ResponseEntity<PaseRegistradoResponse> registrarPaseDeLista(
      String idempotencyKey, RegistrarPaseDeListaRequest peticion) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            AsistenciaResponses.paseRegistrado(
                asistencia.registrarPase(
                    new RegistrarPaseDeListaRemota(
                        peticion.getAulaId(),
                        peticion.getFecha(),
                        idempotencyKey,
                        peticion.getItems().stream().map(AsistenciaController::item).toList(),
                        tokens.actual()))));
  }

  @Override
  public ResponseEntity<SincronizacionResponse> sincronizarPaseDeLista(
      String idempotencyKey, SincronizarPaseDeListaRequest peticion) {
    ResultadoSincronizacionRemota resultado =
        asistencia.sincronizar(
            new SincronizarAsistenciaRemota(
                peticion.getSesionId(),
                idempotencyKey,
                peticion.getItems().stream().map(AsistenciaController::item).toList(),
                tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.sincronizacion(resultado));
  }

  @Override
  public ResponseEntity<PaseDeListaDetalleResponse> obtenerPaseDeLista(UUID id) {
    return ResponseEntity.ok(
        AsistenciaResponses.detalle(asistencia.obtenerDetalle(id, tokens.actual())));
  }

  @Override
  public ResponseEntity<PaginaAsistenciasResponse> listarAsistenciasDeParalelo(
      UUID id,
      LocalDate desde,
      LocalDate hasta,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    return ResponseEntity.ok(
        AsistenciaResponses.pagina(
            asistencia.consultar(
                new ConsultarAsistenciaRemota(
                    TipoConsulta.AULA,
                    id,
                    desde,
                    hasta,
                    null,
                    tamano(pageSize),
                    pageToken,
                    tokens.actual()))));
  }

  @Override
  public ResponseEntity<PaginaAsistenciasResponse> listarAsistencias(
      LocalDate desde,
      LocalDate hasta,
      @Nullable UUID estudianteId,
      @Nullable UUID paraleloId,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    TipoConsulta tipo;
    UUID entidadId;
    if (estudianteId != null) {
      tipo = TipoConsulta.ESTUDIANTE;
      entidadId = estudianteId;
    } else if (paraleloId != null) {
      tipo = TipoConsulta.AULA;
      entidadId = paraleloId;
    } else {
      throw new AsistenciaRemotaException(
          Codigo.INVALIDO, "estudianteId or paraleloId is required");
    }
    return ResponseEntity.ok(
        AsistenciaResponses.pagina(
            asistencia.consultar(
                new ConsultarAsistenciaRemota(
                    tipo,
                    entidadId,
                    desde,
                    hasta,
                    null,
                    tamano(pageSize),
                    pageToken,
                    tokens.actual()))));
  }

  @Override
  public ResponseEntity<RegistroAsistenciaResponse> corregirAsistencia(
      UUID id, String ifMatch, CorregirAsistenciaRequest peticion) {
    RegistroAsistenciaRemoto registro =
        asistencia.corregir(
            new CorregirAsistenciaRemota(
                id,
                peticion.getEstado().getValue(),
                version(ifMatch),
                instante(peticion.getDispositivoRegistradoEn()),
                peticion.getDispositivoOffsetMinutos(),
                tokens.actual()));
    return ResponseEntity.ok()
        .eTag(String.valueOf(registro.version()))
        .body(AsistenciaResponses.registro(registro));
  }

  @Override
  public ResponseEntity<PaginaJustificacionesResponse> listarJustificaciones(
      @Nullable JustificacionEstado estado,
      @Nullable UUID estudianteId,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    return ResponseEntity.ok(
        AsistenciaResponses.paginaJustificaciones(
            asistencia.listarJustificaciones(
                new ConsultarJustificacionesRemota(
                    estado == null ? null : estado.getValue(),
                    estudianteId,
                    tamano(pageSize),
                    pageToken,
                    tokens.actual()))));
  }

  @Override
  public ResponseEntity<JustificacionResponse> crearJustificacion(
      String idempotencyKey, CrearJustificacionRequest peticion) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            AsistenciaResponses.justificacion(
                asistencia.crearJustificacion(
                    new CrearJustificacionRemota(
                        peticion.getAsistenciaId(),
                        peticion.getMotivo(),
                        peticion.getArchivoEvidenciaId(),
                        idempotencyKey,
                        tokens.actual()))));
  }

  @Override
  public ResponseEntity<JustificacionResponse> aprobarJustificacion(
      UUID id, String idempotencyKey) {
    return ResponseEntity.ok(
        AsistenciaResponses.justificacion(
            asistencia.decidirJustificacion(
                new DecidirJustificacionRemota(id, true, null, idempotencyKey, tokens.actual()))));
  }

  @Override
  public ResponseEntity<JustificacionResponse> rechazarJustificacion(
      UUID id, String idempotencyKey, RechazarJustificacionRequest peticion) {
    return ResponseEntity.ok(
        AsistenciaResponses.justificacion(
            asistencia.decidirJustificacion(
                new DecidirJustificacionRemota(
                    id, false, peticion.getMotivo(), idempotencyKey, tokens.actual()))));
  }

  @Override
  public ResponseEntity<ReglasInasistenciaResponse> obtenerReglasDeInasistencia() {
    ReglasInasistenciaRemota reglas = asistencia.obtenerReglas(tokens.actual());
    return ResponseEntity.ok()
        .eTag(String.valueOf(reglas.version()))
        .body(AsistenciaResponses.reglas(reglas));
  }

  @Override
  public ResponseEntity<ReglasInasistenciaResponse> actualizarReglasDeInasistencia(
      String ifMatch, ActualizarReglasInasistenciaRequest peticion) {
    ReglasInasistenciaRemota reglas =
        asistencia.actualizarReglas(
            new ActualizarReglasInasistenciaRemota(
                peticion.getDiasCorreccion(),
                peticion.getDiasFaltaConsecutiva(),
                peticion.getUmbralPreaviso(),
                peticion.getUmbralCritico(),
                version(ifMatch),
                tokens.actual()));
    return ResponseEntity.ok()
        .eTag(String.valueOf(reglas.version()))
        .body(AsistenciaResponses.reglas(reglas));
  }

  @Override
  public ResponseEntity<PaginaResumenesResponse> listarResumenesDeAsistencia(
      LocalDate desde,
      LocalDate hasta,
      @Nullable UUID estudianteId,
      @Nullable UUID paraleloId,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    return ResponseEntity.ok(
        AsistenciaResponses.paginaResumenes(
            asistencia.listarResumenes(
                new ConsultarResumenesRemota(
                    estudianteId,
                    paraleloId,
                    desde,
                    hasta,
                    tamano(pageSize),
                    pageToken,
                    tokens.actual()))));
  }

  @Override
  public ResponseEntity<ResumenAsistenciaResponse> obtenerResumenDeAsistencia(
      UUID estudianteId, LocalDate desde, LocalDate hasta, @Nullable UUID paraleloId) {
    ResumenAsistenciaRemota resumen =
        asistencia.obtenerResumen(
            new ConsultarResumenRemota(estudianteId, paraleloId, desde, hasta, tokens.actual()));
    return ResponseEntity.ok(AsistenciaResponses.resumen(resumen));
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

  private static long version(String ifMatch) {
    String limpio = ifMatch.trim();
    if (limpio.startsWith("W/")) {
      limpio = limpio.substring(2);
    }
    if (limpio.length() >= 2 && limpio.startsWith("\"") && limpio.endsWith("\"")) {
      limpio = limpio.substring(1, limpio.length() - 1);
    }
    try {
      return Long.parseLong(limpio);
    } catch (NumberFormatException exception) {
      throw new AsistenciaRemotaException(
          Codigo.INVALIDO, "If-Match must carry the entity version");
    }
  }
}
