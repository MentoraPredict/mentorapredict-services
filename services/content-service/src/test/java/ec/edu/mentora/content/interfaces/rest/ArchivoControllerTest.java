package ec.edu.mentora.content.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.content.application.EmitirEnlaceSubidaCommand;
import ec.edu.mentora.content.application.EnlaceSubidaService;
import ec.edu.mentora.content.application.ResultadoEnlaceSubida;
import ec.edu.mentora.content.application.SagaArchivoService;
import ec.edu.mentora.content.application.port.out.ActorProvider;
import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida.EnlaceFirmado;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** HTTP contract of the signed upload link, pending report and reprocess endpoints. */
@SuppressWarnings({"NullAway", "checkstyle:VisibilityModifier"})
class ArchivoControllerTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID SAGA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");
  private static final String HASH = "a".repeat(64);
  private static final String URL =
      "https://s3.local/mentora/instituciones/test?X-Amz-Signature=abc";

  private final EnlaceSubidaService enlaces = mock(EnlaceSubidaService.class);
  private final SagaArchivoService sagas = mock(SagaArchivoService.class);
  private final ActorProvider actores = mock(ActorProvider.class);
  private final Actor actor = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new ArchivoController(enlaces, sagas, actores))
            .setControllerAdvice(new ContenidoExceptionHandler())
            .build();
    when(actores.actual()).thenReturn(actor);
  }

  @Test
  void issuingALinkReturnsCreatedWithTheSignedUrlAndSaga() throws Exception {
    SagaArchivo saga = emitida();
    when(enlaces.emitir(eq(CONTENIDO), any(EmitirEnlaceSubidaCommand.class), eq(actor)))
        .thenReturn(
            new ResultadoEnlaceSubida(saga, new EnlaceFirmado(URL, AHORA.plusSeconds(300), "PUT")));

    mvc.perform(
            post("/v1/contenidos/{contenidoId}/enlace-de-subida", CONTENIDO)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"tipoMime\":\"application/pdf\",\"tamanoBytes\":2048,\"hashSha256\":\""
                        + HASH
                        + "\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sagaId").value(SAGA.toString()))
        .andExpect(jsonPath("$.archivoId").value(ARCHIVO.toString()))
        .andExpect(jsonPath("$.estado").value("ENLACE_EMITIDO"))
        .andExpect(jsonPath("$.metodo").value("PUT"))
        .andExpect(jsonPath("$.url").value(URL))
        .andExpect(jsonPath("$.expiraEn").value("2026-09-01T12:05:00Z"))
        .andExpect(jsonPath("$.tipoMime").value("application/pdf"))
        .andExpect(jsonPath("$.tamanoBytes").value(2048))
        .andExpect(jsonPath("$.hashSha256").value(HASH));

    ArgumentCaptor<EmitirEnlaceSubidaCommand> comando =
        ArgumentCaptor.forClass(EmitirEnlaceSubidaCommand.class);
    verify(enlaces).emitir(eq(CONTENIDO), comando.capture(), eq(actor));
    assertThat(comando.getValue().tipoMime()).isEqualTo("application/pdf");
    assertThat(comando.getValue().tamanoBytes()).isEqualTo(2048L);
    assertThat(comando.getValue().hashSha256()).isEqualTo(HASH);
  }

  @Test
  void anIncompleteLinkRequestIsBadRequestWithFieldErrors() throws Exception {
    mvc.perform(
            post("/v1/contenidos/{contenidoId}/enlace-de-subida", CONTENIDO)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoMime\":\"application/pdf\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CNT-VALIDACION"))
        .andExpect(jsonPath("$.errors").isArray());
  }

  @Test
  void issuingALinkMapsDomainAndSecurityErrors() throws Exception {
    when(enlaces.emitir(eq(CONTENIDO), any(EmitirEnlaceSubidaCommand.class), eq(actor)))
        .thenThrow(new IllegalArgumentException("File type not allowed"));
    performLink()
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CNT-VALIDACION"));

    when(enlaces.emitir(eq(CONTENIDO), any(EmitirEnlaceSubidaCommand.class), eq(actor)))
        .thenThrow(new AccessDeniedException("Foreign content"));
    performLink()
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CNT-PROHIBIDO"));

    when(enlaces.emitir(eq(CONTENIDO), any(EmitirEnlaceSubidaCommand.class), eq(actor)))
        .thenThrow(new NotFoundException("CNT-404", "Content not found"));
    performLink().andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CNT-404"));

    when(enlaces.emitir(eq(CONTENIDO), any(EmitirEnlaceSubidaCommand.class), eq(actor)))
        .thenThrow(new ConflictException("CNT-ENLACE-USADO", "The link was already used"));
    performLink()
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CNT-ENLACE-USADO"));
  }

  @Test
  void listingPendingSagasReturnsTheReconciliationReport() throws Exception {
    when(sagas.listarPendientes(actor)).thenReturn(List.of(emitida(), confirmada()));

    mvc.perform(get("/v1/contenidos/sagas/pendientes"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(2))
        .andExpect(jsonPath("$.items[0].id").value(SAGA.toString()))
        .andExpect(jsonPath("$.items[0].estado").value("ENLACE_EMITIDO"))
        .andExpect(jsonPath("$.items[0].enlaceExpiraEn").value("2026-09-01T12:05:00Z"))
        .andExpect(jsonPath("$.items[1].estado").value("EN_ANALISIS"))
        .andExpect(jsonPath("$.items[1].intentosAnalisis").value(1))
        .andExpect(jsonPath("$.items[1].analisisSolicitadoEn").value("2026-09-01T12:00:10Z"));
  }

  @Test
  void listingForAForeignOrNonTeacherActorIsForbidden() throws Exception {
    when(sagas.listarPendientes(actor)).thenThrow(new AccessDeniedException("Not the owner"));

    mvc.perform(get("/v1/contenidos/sagas/pendientes"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CNT-PROHIBIDO"));
  }

  @Test
  void reprocessingReturnsTheUpdatedSaga() throws Exception {
    when(sagas.reprocesar(SAGA, actor)).thenReturn(confirmada());

    mvc.perform(post("/v1/contenidos/sagas/{sagaId}/reprocesar", SAGA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(SAGA.toString()))
        .andExpect(jsonPath("$.contenidoId").value(CONTENIDO.toString()))
        .andExpect(jsonPath("$.estado").value("EN_ANALISIS"))
        .andExpect(jsonPath("$.intentosAnalisis").value(1))
        .andExpect(jsonPath("$.plazoVeredictoEn").value("2026-09-01T12:10:10Z"));
  }

  @Test
  void reprocessingMapsMissingAndUnresolvableSagas() throws Exception {
    when(sagas.reprocesar(SAGA, actor))
        .thenThrow(new NotFoundException("CNT-SAGA-404", "Upload saga not found"));
    mvc.perform(post("/v1/contenidos/sagas/{sagaId}/reprocesar", SAGA))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CNT-SAGA-404"));

    doThrow(new ConflictException("CNT-SAGA-RESUELTA", "Already resolved"))
        .when(sagas)
        .reprocesar(SAGA, actor);
    mvc.perform(post("/v1/contenidos/sagas/{sagaId}/reprocesar", SAGA))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CNT-SAGA-RESUELTA"));
  }

  private org.springframework.test.web.servlet.ResultActions performLink() throws Exception {
    return mvc.perform(
        post("/v1/contenidos/{contenidoId}/enlace-de-subida", CONTENIDO)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"tipoMime\":\"application/pdf\",\"tamanoBytes\":2048,\"hashSha256\":\""
                    + HASH
                    + "\"}"));
  }

  private static SagaArchivo emitida() {
    return SagaArchivo.emitida(
        SAGA,
        TENANT,
        CONTENIDO,
        ARCHIVO,
        HASH,
        "application/pdf",
        2048L,
        AHORA,
        AHORA.plusSeconds(300),
        AHORA.plusSeconds(600));
  }

  private static SagaArchivo confirmada() {
    return emitida().conSubida(AHORA.plusSeconds(10), AHORA.plusSeconds(610));
  }
}
