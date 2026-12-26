package ec.edu.mentora.content.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.content.application.ContenidoService;
import ec.edu.mentora.content.application.CrearContenidoCommand;
import ec.edu.mentora.content.application.ResultadoContenido;
import ec.edu.mentora.content.application.VersionDesactualizadaException;
import ec.edu.mentora.content.application.port.out.ActorProvider;
import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.error.NotFoundException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** HTTP contract of the content endpoints and their problem details. */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SuppressWarnings("NullAway") // Mockito matchers and nullable request fields.
class ContenidoControllerTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final ContenidoService contenidos = mock(ContenidoService.class);
  private final ActorProvider actores = mock(ActorProvider.class);
  private final Actor actor = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new ContenidoController(contenidos, actores))
            .setControllerAdvice(new ContenidoExceptionHandler())
            .build();
    when(actores.actual()).thenReturn(actor);
  }

  @AfterEach
  void limpiar() {
    CorrelationContext.clear();
  }

  @Test
  void creationReturnsCreatedAndAReplayReturnsOk() throws Exception {
    when(contenidos.crear(any(), eq("clave-1"), eq(actor)))
        .thenReturn(new ResultadoContenido(contenido(0, 0), false));

    mvc.perform(
            post("/v1/contenidos")
                .header("Idempotency-Key", "clave-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCrear()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(CONTENIDO.toString()))
        .andExpect(jsonPath("$.estado").value("BORRADOR"));

    when(contenidos.crear(any(), eq("clave-2"), eq(actor)))
        .thenReturn(new ResultadoContenido(contenido(0, 0), true));
    mvc.perform(
            post("/v1/contenidos")
                .header("Idempotency-Key", "clave-2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCrear()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(CONTENIDO.toString()))
        .andExpect(jsonPath("$.tipo").value("TEXTO"))
        .andExpect(jsonPath("$.version").value(0));

    ArgumentCaptor<CrearContenidoCommand> comando =
        ArgumentCaptor.forClass(CrearContenidoCommand.class);
    verify(contenidos, org.mockito.Mockito.atLeastOnce())
        .crear(comando.capture(), eq("clave-2"), eq(actor));
    CrearContenidoCommand capturado = comando.getValue();
    assertThat(capturado.aulaId()).isEqualTo(AULA);
    assertThat(capturado.unidadId()).isEqualTo(UNIDAD);
    assertThat(capturado.titulo()).isEqualTo("Guia 1");
    assertThat(capturado.tipo()).isEqualTo(TipoContenido.TEXTO);
    assertThat(capturado.contenidoTexto()).isEqualTo("Contenido");
  }

  @Test
  void listingReturnsTheItemsVisibleToTheActor() throws Exception {
    when(contenidos.listar(AULA, null, EstadoContenido.PUBLICADO, TipoContenido.TEXTO, actor))
        .thenReturn(List.of(contenido(1, 1)));

    mvc.perform(
            get("/v1/contenidos")
                .param("aulaId", AULA.toString())
                .param("estado", "PUBLICADO")
                .param("tipo", "TEXTO"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].id").value(CONTENIDO.toString()))
        .andExpect(jsonPath("$.items[0].estado").value("PUBLICADO"));
  }

  @Test
  void readingAHiddenContentReturnsAProblemWithItsCodeAndCorrelation() throws Exception {
    CorrelationContext.set("corr-1");
    when(contenidos.obtener(CONTENIDO, actor))
        .thenThrow(new NotFoundException("CNT-404", "Content not found"));

    mvc.perform(get("/v1/contenidos/{contenidoId}", CONTENIDO))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CNT-404"))
        .andExpect(jsonPath("$.type").value("urn:mentora:cnt:problem:CNT-404"))
        .andExpect(jsonPath("$.correlationId").value("corr-1"));
  }

  @Test
  void editingReturnsTheNewVersionAsETagAndRejectsAStaleIfMatch() throws Exception {
    when(contenidos.actualizar(eq(CONTENIDO), any(), eq(0L), eq(actor)))
        .thenReturn(contenido(1, 0));
    when(contenidos.actualizar(eq(CONTENIDO), any(), eq(9L), eq(actor)))
        .thenThrow(new VersionDesactualizadaException(9, 1));

    mvc.perform(
            patch("/v1/contenidos/{contenidoId}", CONTENIDO)
                .header("If-Match", "W/\"0\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Nuevo\"}"))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", "\"1\""))
        .andExpect(jsonPath("$.version").value(1));

    mvc.perform(
            patch("/v1/contenidos/{contenidoId}", CONTENIDO)
                .header("If-Match", "\"9\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Nuevo\"}"))
        .andExpect(status().isPreconditionFailed())
        .andExpect(jsonPath("$.code").value("VERSION_DESACTUALIZADA"));

    mvc.perform(
            patch("/v1/contenidos/{contenidoId}", CONTENIDO)
                .header("If-Match", "no-es-un-numero")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CNT-IF-MATCH"));
  }

  @Test
  void aForbiddenActorReceivesForbidden() throws Exception {
    when(contenidos.obtener(CONTENIDO, actor))
        .thenThrow(new org.springframework.security.access.AccessDeniedException("denied"));

    mvc.perform(get("/v1/contenidos/{contenidoId}", CONTENIDO))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CNT-PROHIBIDO"));
  }

  private static Contenido contenido(long version, int ultimaVersion) {
    Contenido base =
        Contenido.nuevo(
            CONTENIDO,
            TENANT,
            AULA,
            UNIDAD,
            "Guia 1",
            "Descripcion",
            TipoContenido.TEXTO,
            "Contenido",
            null,
            null,
            DOCENTE,
            AHORA);
    Contenido publicado = ultimaVersion > 0 ? base.enviarARevision(AHORA).publicar(1, AHORA) : base;
    if (version == 0) {
      return publicado;
    }
    return publicado.conCambios("Guia 1", null, "Contenido", null, null, AHORA);
  }

  private static String cuerpoCrear() {
    return """
        {
          "aulaId": "%s",
          "unidadId": "%s",
          "titulo": "Guia 1",
          "descripcion": "Descripcion",
          "tipo": "TEXTO",
          "contenidoTexto": "Contenido"
        }
        """
        .formatted(AULA, UNIDAD);
  }
}
