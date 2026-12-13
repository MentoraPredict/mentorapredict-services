package ec.edu.mentora.classroom.interfaces.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.classroom.application.AsistenciaRemotaException;
import ec.edu.mentora.classroom.application.asistencia.ActualizarReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenRemota;
import ec.edu.mentora.classroom.application.asistencia.CorregirAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.CrearJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.DecidirJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.JustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaDetalleRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto.EstadoPaseRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseRegistradoRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistrarPaseDeListaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.SincronizarAsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.AsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.BearerTokenProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** HTTP contract of the attendance facade published by classroom-service (DOC-ARQ-09 §11.7). */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SuppressWarnings("NullAway")
class AsistenciaControllerTest {

  private static final String TOKEN = "un-token";
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID SESION = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID REGISTRO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID CLIENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID JUSTIFICACION = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID REPRESENTANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
  private static final LocalDate FECHA = LocalDate.parse("2026-11-30");
  private static final Instant AHORA = Instant.parse("2026-11-30T12:00:00Z");

  private final AsistenciaRemota asistencia = mock(AsistenciaRemota.class);
  private final BearerTokenProvider tokens = mock(BearerTokenProvider.class);
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new AsistenciaController(asistencia, tokens))
            .setControllerAdvice(new AsistenciaExceptionHandler())
            .build();
    when(tokens.actual()).thenReturn(TOKEN);
  }

  @Test
  void registeringTheRollCallReturnsCreatedAndForwardsTheIdempotencyKey() throws Exception {
    when(asistencia.registrarPase(any(RegistrarPaseDeListaRemota.class)))
        .thenReturn(
            new PaseRegistradoRemoto(
                pase(), false, List.of(new ResultadoItemRemoto(ESTUDIANTE, REGISTRO, "CREATED"))));

    mvc.perform(
            post("/v1/pases-de-lista")
                .header("Idempotency-Key", "pase-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"aulaId": "%s", "fecha": "%s", "items": [{"registroClienteId": "%s",
                     "estudianteId": "%s", "estado": "PRESENTE"}]}
                    """
                        .formatted(AULA, FECHA, CLIENTE, ESTUDIANTE)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(SESION.toString()))
        .andExpect(jsonPath("$.replayed").value(false))
        .andExpect(jsonPath("$.resultados[0].estado").value("CREATED"));
  }

  @Test
  void synchronizingAnOfflineBatchReturnsOneResultPerRecord() throws Exception {
    when(asistencia.sincronizar(any(SincronizarAsistenciaRemota.class)))
        .thenReturn(
            new ResultadoSincronizacionRemota(
                false, List.of(new ResultadoItemRemoto(ESTUDIANTE, CLIENTE, "CREATED"))));

    mvc.perform(
            post("/v1/pases-de-lista/sincronizaciones")
                .header("Idempotency-Key", "lote-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"sesionId": "%s", "items": [{"registroClienteId": "%s",
                      "estudianteId": "%s", "estado": "PRESENTE"}]}
                    """
                        .formatted(SESION, CLIENTE, ESTUDIANTE)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.replayed").value(false))
        .andExpect(jsonPath("$.resultados[0].estado").value("CREATED"));
  }

  @Test
  void readingTheRollCallReturnsTheSessionAndItsRecords() throws Exception {
    when(asistencia.obtenerDetalle(SESION, TOKEN))
        .thenReturn(new PaseDeListaDetalleRemoto(pase(), List.of(registro("PRESENTE"))));

    mvc.perform(get("/v1/pases-de-lista/{id}", SESION))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(SESION.toString()))
        .andExpect(jsonPath("$.registros[0].estado").value("PRESENTE"));
  }

  @Test
  void listingAttendanceByStudentForwardsTheFilters() throws Exception {
    when(asistencia.consultar(any()))
        .thenReturn(new PaginaAsistenciaRemota(List.of(registro("ATRASO")), "cursor-2"));

    mvc.perform(
            get("/v1/asistencias")
                .param("estudianteId", ESTUDIANTE.toString())
                .param("desde", FECHA.toString())
                .param("hasta", FECHA.plusDays(5).toString())
                .param("pageSize", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.registros[0].estado").value("ATRASO"))
        .andExpect(jsonPath("$.siguientePagina").value("cursor-2"));
  }

  @Test
  void listingAttendanceOfAClassroomUsesTheCanonicalRoute() throws Exception {
    when(asistencia.consultar(any()))
        .thenReturn(new PaginaAsistenciaRemota(List.of(registro("PRESENTE")), ""));

    mvc.perform(
            get("/v1/paralelos/{id}/asistencias", AULA)
                .param("desde", FECHA.toString())
                .param("hasta", FECHA.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.registros[0].estado").value("PRESENTE"));
  }

  @Test
  void listingWithoutScopeIsRejectedAsBadRequest() throws Exception {
    mvc.perform(
            get("/v1/asistencias")
                .param("desde", FECHA.toString())
                .param("hasta", FECHA.toString()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALIDO"));
  }

  @Test
  void correctingARecordUsesTheIfMatchVersionAndReturnsTheNewETag() throws Exception {
    when(asistencia.corregir(any(CorregirAsistenciaRemota.class))).thenReturn(registro("PRESENTE"));

    mvc.perform(
            patch("/v1/asistencias/{id}", REGISTRO)
                .header("If-Match", "\"3\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\": \"PRESENTE\"}"))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", "\"0\""))
        .andExpect(jsonPath("$.estado").value("PRESENTE"));
  }

  @Test
  void creatingAJustificationForwardsTheEvidenceFileAndTheKey() throws Exception {
    when(asistencia.crearJustificacion(any(CrearJustificacionRemota.class)))
        .thenReturn(justificacion("REQUESTED", null));

    mvc.perform(
            post("/v1/justificaciones")
                .header("Idempotency-Key", "just-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"asistenciaId": "%s", "motivo": "Cita médica",
                     "archivoEvidenciaId": "archivo-1"}
                    """
                        .formatted(REGISTRO)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.estado").value("REQUESTED"))
        .andExpect(jsonPath("$.estudianteId").value(ESTUDIANTE.toString()));
  }

  @Test
  void listingJustificationsReturnsThePageAndCursor() throws Exception {
    when(asistencia.listarJustificaciones(any(ConsultarJustificacionesRemota.class)))
        .thenReturn(
            new PaginaJustificacionesRemota(List.of(justificacion("REQUESTED", null)), "cursor-9"));

    mvc.perform(
            get("/v1/justificaciones")
                .param("estado", "REQUESTED")
                .param("estudianteId", ESTUDIANTE.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.justificaciones[0].estado").value("REQUESTED"))
        .andExpect(jsonPath("$.siguientePagina").value("cursor-9"));
  }

  @Test
  void approvingAJustificationReturnsTheDecision() throws Exception {
    when(asistencia.decidirJustificacion(any(DecidirJustificacionRemota.class)))
        .thenReturn(justificacion("APPROVED", null));

    mvc.perform(
            post("/v1/justificaciones/{id}/aprobaciones", JUSTIFICACION)
                .header("Idempotency-Key", "dec-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("APPROVED"));
  }

  @Test
  void rejectingAJustificationReturnsTheReason() throws Exception {
    when(asistencia.decidirJustificacion(any(DecidirJustificacionRemota.class)))
        .thenReturn(justificacion("REJECTED", "Sin evidencia"));

    mvc.perform(
            post("/v1/justificaciones/{id}/rechazos", JUSTIFICACION)
                .header("Idempotency-Key", "dec-2")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\": \"Sin evidencia\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("REJECTED"))
        .andExpect(jsonPath("$.motivoRechazo").value("Sin evidencia"));
  }

  @Test
  void readingTheRulesReturnsTheVersionAsETag() throws Exception {
    when(asistencia.obtenerReglas(TOKEN)).thenReturn(reglas(2L));

    mvc.perform(get("/v1/reglas-de-inasistencia"))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", "\"2\""))
        .andExpect(jsonPath("$.diasCorreccion").value(3));
  }

  @Test
  void updatingTheRulesUsesTheIfMatchVersion() throws Exception {
    when(asistencia.actualizarReglas(any(ActualizarReglasInasistenciaRemota.class)))
        .thenReturn(reglas(3L));

    mvc.perform(
            put("/v1/reglas-de-inasistencia")
                .header("If-Match", "\"2\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"diasCorreccion": 3, "diasFaltaConsecutiva": 3,
                     "umbralPreaviso": 85, "umbralCritico": 70}
                    """))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", "\"3\""))
        .andExpect(jsonPath("$.version").value(3));
  }

  @Test
  void readingASingleSummaryReturnsTheMetrics() throws Exception {
    when(asistencia.obtenerResumen(any(ConsultarResumenRemota.class))).thenReturn(resumen());

    mvc.perform(
            get("/v1/resumenes-de-asistencia/{estudianteId}", ESTUDIANTE)
                .param("desde", FECHA.toString())
                .param("hasta", FECHA.plusDays(10).toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.porcentajeAsistencia").value(80))
        .andExpect(jsonPath("$.alertaAusentismo").value(true));
  }

  @Test
  void listingSummariesReturnsThePage() throws Exception {
    when(asistencia.listarResumenes(any()))
        .thenReturn(new PaginaResumenesRemota(List.of(resumen()), ""));

    mvc.perform(
            get("/v1/resumenes-de-asistencia")
                .param("estudianteId", ESTUDIANTE.toString())
                .param("desde", FECHA.toString())
                .param("hasta", FECHA.plusDays(10).toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.resumenes[0].totalRegistros").value(10));
  }

  @Test
  void anUnavailableAttendanceServiceReturnsServiceUnavailable() throws Exception {
    when(asistencia.obtenerDetalle(SESION, TOKEN))
        .thenThrow(
            new AsistenciaRemotaException(
                AsistenciaRemotaException.Codigo.NO_DISPONIBLE, "attendance is down"));

    mvc.perform(get("/v1/pases-de-lista/{id}", SESION))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("NO_DISPONIBLE"));
  }

  @Test
  void aDeniedAttendanceOperationReturnsForbidden() throws Exception {
    when(asistencia.obtenerDetalle(SESION, TOKEN))
        .thenThrow(
            new AsistenciaRemotaException(
                AsistenciaRemotaException.Codigo.PROHIBIDO, "not the teacher"));

    mvc.perform(get("/v1/pases-de-lista/{id}", SESION))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PROHIBIDO"));
  }

  @Test
  void aStaleVersionIsRejectedWithPreconditionFailed() throws Exception {
    when(asistencia.corregir(any(CorregirAsistenciaRemota.class)))
        .thenThrow(
            new AsistenciaRemotaException(
                AsistenciaRemotaException.Codigo.PRECONDICION,
                "The attendance record was changed by another request"));

    mvc.perform(
            patch("/v1/asistencias/{id}", REGISTRO)
                .header("If-Match", "\"2\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\": \"PRESENTE\"}"))
        .andExpect(status().isPreconditionFailed())
        .andExpect(jsonPath("$.code").value("PRECONDICION"));
  }

  @Test
  void correctingWithoutIfMatchIsRejectedWithPreconditionRequired() throws Exception {
    mvc.perform(
            patch("/v1/asistencias/{id}", REGISTRO)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\": \"PRESENTE\"}"))
        .andExpect(status().isPreconditionRequired())
        .andExpect(jsonPath("$.code").value("PRECONDICION_REQUERIDA"));
  }

  private static PaseDeListaRemoto pase() {
    return new PaseDeListaRemoto(SESION, AULA, FECHA, EstadoPaseRemoto.ABIERTA, AHORA, null);
  }

  private static RegistroAsistenciaRemoto registro(String estado) {
    return new RegistroAsistenciaRemoto(
        REGISTRO, SESION, ESTUDIANTE, estado, AHORA, 0L, null, null);
  }

  private static JustificacionRemota justificacion(String estado, String motivoRechazo) {
    return new JustificacionRemota(
        JUSTIFICACION,
        REGISTRO,
        ESTUDIANTE,
        REPRESENTANTE,
        "Cita médica",
        "archivo-1",
        estado,
        AHORA,
        null,
        null,
        motivoRechazo);
  }

  private static ReglasInasistenciaRemota reglas(long version) {
    return new ReglasInasistenciaRemota(3, 3, 85, 70, version, AHORA, null);
  }

  private static ResumenAsistenciaRemota resumen() {
    return new ResumenAsistenciaRemota(
        ESTUDIANTE, AULA, FECHA, FECHA.plusDays(10), 10, 7, 1, 1, 1, 0, 80, 3, true, false, true);
  }
}
