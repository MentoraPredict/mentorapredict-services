package ec.edu.mentora.classroom.interfaces.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.classroom.application.AsistenciaRemotaException;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto.EstadoPaseRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistrarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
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

/** HTTP contract of the attendance facade published by classroom-service. */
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
  void openingTheRollCallReturnsCreatedAndForwardsTheToken() throws Exception {
    when(asistencia.abrir(
            argThat(
                comando ->
                    comando.aulaId().equals(AULA)
                        && comando.fecha().equals(FECHA)
                        && comando.autorizacion().equals(TOKEN))))
        .thenReturn(
            new PaseDeListaRemoto(SESION, AULA, FECHA, EstadoPaseRemoto.ABIERTA, AHORA, null));

    mvc.perform(
            post("/v1/pases-de-lista")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"aulaId": "%s", "fecha": "%s"}
                    """
                        .formatted(AULA, FECHA)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(SESION.toString()))
        .andExpect(jsonPath("$.estado").value("ABIERTA"))
        .andExpect(jsonPath("$.cerradaEn").doesNotExist());
  }

  @Test
  void recordingAttendanceForwardsTheIdempotencyKeyAndReturnsCreated() throws Exception {
    when(asistencia.registrar(any(RegistrarAsistenciaRemota.class)))
        .thenReturn(registro("PRESENTE"));

    mvc.perform(
            post("/v1/pases-de-lista/{sesionId}/registros", SESION)
                .header("Idempotency-Key", "clave-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"estudianteId": "%s", "estado": "PRESENTE"}
                    """
                        .formatted(ESTUDIANTE)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(REGISTRO.toString()))
        .andExpect(jsonPath("$.estado").value("PRESENTE"))
        .andExpect(jsonPath("$.version").value(0));
  }

  @Test
  void listingTheRollCallReturnsThePageAndItsCursor() throws Exception {
    when(asistencia.consultar(any()))
        .thenReturn(new PaginaAsistenciaRemota(List.of(registro("ATRASO")), "cursor-2"));

    mvc.perform(
            get("/v1/pases-de-lista/{sesionId}/registros", SESION)
                .param("estado", "ATRASO")
                .param("pageSize", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.registros[0].estado").value("ATRASO"))
        .andExpect(jsonPath("$.siguientePagina").value("cursor-2"));
  }

  @Test
  void synchronizingAnOfflineBatchReturnsOneResultPerRecord() throws Exception {
    when(asistencia.sincronizar(any(SincronizarAsistenciaRemota.class)))
        .thenReturn(
            new ResultadoSincronizacionRemota(
                false, List.of(new ResultadoItemRemoto(ESTUDIANTE, CLIENTE, "CREATED"))));

    mvc.perform(
            post("/v1/pases-de-lista/{sesionId}/sincronizacion", SESION)
                .header("Idempotency-Key", "lote-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"items": [{"registroClienteId": "%s", "estudianteId": "%s",
                      "estado": "PRESENTE"}]}
                    """
                        .formatted(CLIENTE, ESTUDIANTE)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.replayed").value(false))
        .andExpect(jsonPath("$.resultados[0].estado").value("CREATED"))
        .andExpect(jsonPath("$.resultados[0].registroId").value(CLIENTE.toString()));
  }

  @Test
  void anUnavailableAttendanceServiceReturnsServiceUnavailable() throws Exception {
    when(asistencia.obtener(eq(SESION), eq(TOKEN)))
        .thenThrow(
            new AsistenciaRemotaException(
                AsistenciaRemotaException.Codigo.NO_DISPONIBLE, "attendance is down"));

    mvc.perform(get("/v1/pases-de-lista/{sesionId}", SESION))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("NO_DISPONIBLE"));
  }

  @Test
  void aDeniedAttendanceOperationReturnsForbidden() throws Exception {
    when(asistencia.obtener(eq(SESION), eq(TOKEN)))
        .thenThrow(
            new AsistenciaRemotaException(
                AsistenciaRemotaException.Codigo.PROHIBIDO, "not the teacher"));

    mvc.perform(get("/v1/pases-de-lista/{sesionId}", SESION))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PROHIBIDO"));
  }

  private static RegistroAsistenciaRemoto registro(String estado) {
    return new RegistroAsistenciaRemoto(
        REGISTRO, SESION, ESTUDIANTE, estado, AHORA, 0L, null, null);
  }
}
