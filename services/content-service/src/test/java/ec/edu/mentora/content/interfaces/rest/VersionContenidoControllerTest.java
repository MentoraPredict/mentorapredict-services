package ec.edu.mentora.content.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.content.application.ArchivoEnCuarentenaException;
import ec.edu.mentora.content.application.PublicarVersionCommand;
import ec.edu.mentora.content.application.ResultadoVersion;
import ec.edu.mentora.content.application.VersionContenidoService;
import ec.edu.mentora.content.application.VersionDesactualizadaException;
import ec.edu.mentora.content.application.port.out.ActorProvider;
import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** HTTP contract of the version history and publication endpoints. */
@SuppressWarnings("NullAway") // Mockito matchers and nullable optional request body.
class VersionContenidoControllerTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID VERSION = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final VersionContenidoService versiones = mock(VersionContenidoService.class);
  private final ActorProvider actores = mock(ActorProvider.class);
  private final Actor actor = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new VersionContenidoController(versiones, actores))
            .setControllerAdvice(new ContenidoExceptionHandler())
            .build();
    when(actores.actual()).thenReturn(actor);
  }

  @Test
  void publishingReturnsCreatedWithTheImmutableSnapshot() throws Exception {
    when(versiones.publicar(eq(CONTENIDO), any(), eq("clave-1"), eq(0L), eq(actor)))
        .thenReturn(new ResultadoVersion(version(), true));

    mvc.perform(
            post("/v1/contenidos/{contenidoId}/versiones", CONTENIDO)
                .header("Idempotency-Key", "clave-1")
                .header("If-Match", "\"0\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"contenidoTexto\":\"publicado\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(VERSION.toString()))
        .andExpect(jsonPath("$.numero").value(1))
        .andExpect(jsonPath("$.hashContenido").value("hash"))
        .andExpect(jsonPath("$.publicadoPor").value(DOCENTE.toString()));

    ArgumentCaptor<PublicarVersionCommand> comando =
        ArgumentCaptor.forClass(PublicarVersionCommand.class);
    verify(versiones).publicar(eq(CONTENIDO), comando.capture(), eq("clave-1"), eq(0L), eq(actor));
    assertThat(comando.getValue().contenidoTexto()).isEqualTo("publicado");
  }

  @Test
  void publishingWithoutBodyAndWithWeakETagIsAccepted() throws Exception {
    when(versiones.publicar(
            eq(CONTENIDO), nullable(PublicarVersionCommand.class), eq("k"), eq(2L), eq(actor)))
        .thenReturn(new ResultadoVersion(version(), true));

    mvc.perform(
            post("/v1/contenidos/{contenidoId}/versiones", CONTENIDO)
                .header("Idempotency-Key", "k")
                .header("If-Match", "W/\"2\""))
        .andExpect(status().isCreated());
    verify(versiones)
        .publicar(
            eq(CONTENIDO), nullable(PublicarVersionCommand.class), eq("k"), eq(2L), eq(actor));
  }

  @Test
  void aReplayedKeyReturnsOk() throws Exception {
    when(versiones.publicar(eq(CONTENIDO), any(), eq("clave-1"), eq(0L), eq(actor)))
        .thenReturn(new ResultadoVersion(version(), false));

    mvc.perform(
            post("/v1/contenidos/{contenidoId}/versiones", CONTENIDO)
                .header("Idempotency-Key", "clave-1")
                .header("If-Match", "\"0\""))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.numero").value(1));
  }

  @Test
  void aStaleIfMatchReturnsPreconditionFailedWithCode() throws Exception {
    when(versiones.publicar(eq(CONTENIDO), any(), eq("clave-1"), eq(0L), eq(actor)))
        .thenThrow(new VersionDesactualizadaException(0, 1));

    mvc.perform(
            post("/v1/contenidos/{contenidoId}/versiones", CONTENIDO)
                .header("Idempotency-Key", "clave-1")
                .header("If-Match", "\"0\""))
        .andExpect(status().isPreconditionFailed())
        .andExpect(jsonPath("$.code").value("VERSION_DESACTUALIZADA"));
  }

  @Test
  void aQuarantinedFileReturnsConflictWithCode() throws Exception {
    when(versiones.publicar(eq(CONTENIDO), any(), eq("clave-1"), eq(0L), eq(actor)))
        .thenThrow(new ArchivoEnCuarentenaException("The referenced file is not released"));

    mvc.perform(
            post("/v1/contenidos/{contenidoId}/versiones", CONTENIDO)
                .header("Idempotency-Key", "clave-1")
                .header("If-Match", "\"0\""))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ARCHIVO_EN_CUARENTENA"));
  }

  @Test
  void anInvalidIfMatchIsBadRequest() throws Exception {
    mvc.perform(
            post("/v1/contenidos/{contenidoId}/versiones", CONTENIDO)
                .header("Idempotency-Key", "clave-1")
                .header("If-Match", "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CNT-IF-MATCH"));
  }

  @Test
  void listingTheHistoryReturnsItsItems() throws Exception {
    when(versiones.listar(CONTENIDO, actor)).thenReturn(List.of(version()));

    mvc.perform(get("/v1/contenidos/{contenidoId}/versiones", CONTENIDO))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contenidoId").value(CONTENIDO.toString()))
        .andExpect(jsonPath("$.items[0].id").value(VERSION.toString()))
        .andExpect(jsonPath("$.items[0].numero").value(1));
  }

  private static VersionContenido version() {
    return new VersionContenido(
        VERSION,
        TENANT,
        CONTENIDO,
        1,
        "Guia 1",
        null,
        TipoContenido.TEXTO,
        "Contenido",
        null,
        null,
        DOCENTE,
        AHORA,
        "hash");
  }
}
