package ec.edu.mentora.assignment.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.assignment.application.ActualizarTareaCommand;
import ec.edu.mentora.assignment.application.CrearTareaCommand;
import ec.edu.mentora.assignment.application.ResultadoTarea;
import ec.edu.mentora.assignment.application.TareaService;
import ec.edu.mentora.assignment.application.VersionDesactualizadaException;
import ec.edu.mentora.assignment.application.port.out.ActorProvider;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.assignment.application.port.out.ZonaHorariaProvider;
import ec.edu.mentora.assignment.domain.CriterioRubrica;
import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Rubrica;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.assignment.domain.ZonaHorariaInstitucion;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.testing.FixedClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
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

/** HTTP contract of the assignment endpoints and their problem details. */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SuppressWarnings("NullAway") // Mockito matchers and nullable request fields.
class TareaControllerTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID TAREA = UUID.fromString("0190f2b4-0000-7000-8000-000000000401");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID RUBRICA = UUID.fromString("0190f2b4-0000-7000-8000-000000000701");
  private static final UUID CRITERIO_1 = UUID.fromString("0190f2b4-0000-7000-8000-000000000711");
  private static final UUID CRITERIO_2 = UUID.fromString("0190f2b4-0000-7000-8000-000000000712");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant VENCE = Instant.parse("2026-09-10T02:00:00Z");
  private static final ZonaHorariaInstitucion ZONA =
      ZonaHorariaInstitucion.de(ZonaHorariaInstitucion.POR_DEFECTO);

  private final TareaService tareas = mock(TareaService.class);
  private final ActorProvider actores = mock(ActorProvider.class);
  private final ZonaHorariaProvider zonas = () -> ZONA;
  private final FixedClockProvider reloj = new FixedClockProvider(AHORA);
  private final Actor actor = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new TareaController(tareas, actores, zonas, reloj))
            .setControllerAdvice(new TareaExceptionHandler())
            .build();
    when(actores.actual()).thenReturn(actor);
  }

  @AfterEach
  void limpiar() {
    CorrelationContext.clear();
  }

  @Test
  void creationAcceptsTheClientOffsetConvertsItToUtcAndReturnsTheInstitutionTime()
      throws Exception {
    when(tareas.crear(any(), eq("clave-1"), eq(actor)))
        .thenReturn(new ResultadoTarea(tareaPublicada(), true));

    mvc.perform(
            post("/v1/aulas/{aulaId}/tareas", AULA)
                .header("Idempotency-Key", "clave-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCrear(false)))
        .andExpect(status().isCreated())
        .andExpect(header().string("ETag", "\"1\""))
        .andExpect(jsonPath("$.tareaId").value(TAREA.toString()))
        .andExpect(jsonPath("$.aulaId").value(AULA.toString()))
        .andExpect(jsonPath("$.estado").value("PUBLICADA"))
        .andExpect(jsonPath("$.puntajeMaximo").value("10.00"))
        .andExpect(jsonPath("$.venceEn").value("2026-09-10T02:00:00Z"))
        .andExpect(jsonPath("$.venceEnInstitucion").value("2026-09-09T21:00:00-05:00"))
        .andExpect(jsonPath("$.zonaHorariaInstitucion").value("America/Guayaquil"))
        .andExpect(jsonPath("$.vencida").value(false))
        .andExpect(jsonPath("$.version").value(1))
        .andExpect(jsonPath("$.rubrica.rubricaId").value(RUBRICA.toString()))
        .andExpect(jsonPath("$.rubrica.totalPorcentaje").value("100.00"))
        .andExpect(jsonPath("$.rubrica.criterios[0].porcentaje").value("40.00"));

    ArgumentCaptor<CrearTareaCommand> comando = ArgumentCaptor.forClass(CrearTareaCommand.class);
    verify(tareas).crear(comando.capture(), eq("clave-1"), eq(actor));
    CrearTareaCommand capturado = comando.getValue();
    assertThat(capturado.aulaId()).isEqualTo(AULA);
    assertThat(capturado.unidadId()).isEqualTo(UNIDAD);
    assertThat(capturado.titulo()).isEqualTo("Ensayo 1");
    assertThat(capturado.descripcion()).isEqualTo("Escriba un ensayo");
    assertThat(capturado.puntajeMaximo()).isEqualByComparingTo("10");
    assertThat(capturado.venceEn()).isEqualTo(VENCE);
    assertThat(capturado.permiteEntregaTardia()).isFalse();
    assertThat(capturado.borrador()).isFalse();
    assertThat(capturado.rubrica()).hasSize(2);
    assertThat(capturado.rubrica().get(0).descripcion()).isEqualTo("Contenido");
    assertThat(capturado.rubrica().get(0).porcentaje()).isEqualByComparingTo("40");
    assertThat(capturado.rubrica().get(1).porcentaje()).isEqualByComparingTo("60");
  }

  @Test
  void creationAcceptsADraftFlagAndAReplayAnswersOk() throws Exception {
    Tarea borrador = borrador();
    when(tareas.crear(any(), eq("clave-2"), eq(actor)))
        .thenReturn(new ResultadoTarea(borrador, true));
    when(tareas.crear(any(), eq("clave-3"), eq(actor)))
        .thenReturn(new ResultadoTarea(borrador, false));

    mvc.perform(
            post("/v1/aulas/{aulaId}/tareas", AULA)
                .header("Idempotency-Key", "clave-2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCrear(true)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.estado").value("BORRADOR"))
        .andExpect(jsonPath("$.publicadaEn").doesNotExist());

    mvc.perform(
            post("/v1/aulas/{aulaId}/tareas", AULA)
                .header("Idempotency-Key", "clave-3")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCrear(true)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tareaId").value(TAREA.toString()));

    ArgumentCaptor<CrearTareaCommand> comando = ArgumentCaptor.forClass(CrearTareaCommand.class);
    verify(tareas, org.mockito.Mockito.times(2)).crear(comando.capture(), any(), eq(actor));
    assertThat(comando.getAllValues()).allMatch(CrearTareaCommand::borrador);
  }

  @Test
  void aRubricWithABadSumAnswersBadRequestWithTheClearMessage() throws Exception {
    when(tareas.crear(any(), eq("clave-4"), eq(actor)))
        .thenThrow(
            new IllegalArgumentException(
                "La rúbrica debe sumar exactamente 100 %; la suma actual es 90.00 %"));

    mvc.perform(
            post("/v1/aulas/{aulaId}/tareas", AULA)
                .header("Idempotency-Key", "clave-4")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoCrear(false)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("ASG-VALIDACION"))
        .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("100 %")))
        .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("90.00")));
  }

  @Test
  void listingReturnsTheAssignmentsVisibleToTheActor() throws Exception {
    when(tareas.listar(AULA, UNIDAD, EstadoTarea.PUBLICADA, actor))
        .thenReturn(List.of(tareaPublicada()));

    mvc.perform(
            get("/v1/aulas/{aulaId}/tareas", AULA)
                .param("unidadId", UNIDAD.toString())
                .param("estado", "PUBLICADA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].tareaId").value(TAREA.toString()))
        .andExpect(jsonPath("$.items[0].estado").value("PUBLICADA"));
  }

  @Test
  void aHiddenDraftAnswersNotFoundWithProblemDetailsAndCorrelation() throws Exception {
    CorrelationContext.set("corr-1");
    when(tareas.obtener(TAREA, actor))
        .thenThrow(
            new NotFoundException("ASG-TAREA-NO-ENCONTRADA", "No se encontró la tarea: " + TAREA));

    mvc.perform(get("/v1/tareas/{tareaId}", TAREA))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ASG-TAREA-NO-ENCONTRADA"))
        .andExpect(jsonPath("$.type").value("urn:mentora:asg:problem:ASG-TAREA-NO-ENCONTRADA"))
        .andExpect(jsonPath("$.correlationId").value("corr-1"));
  }

  @Test
  void editingReturnsTheNewVersionAsETagAndRejectsAStaleIfMatch() throws Exception {
    Tarea editada = tareaPublicada().conCambios("Ensayo 2", null, null, null, true, null, AHORA);
    when(tareas.actualizar(eq(TAREA), any(), eq(1L), eq(actor))).thenReturn(editada);
    when(tareas.actualizar(eq(TAREA), any(), eq(9L), eq(actor)))
        .thenThrow(new VersionDesactualizadaException(9, 2));

    mvc.perform(
            patch("/v1/tareas/{tareaId}", TAREA)
                .header("If-Match", "W/\"1\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Ensayo 2\",\"permiteEntregaTardia\":true}"))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", "\"2\""))
        .andExpect(jsonPath("$.titulo").value("Ensayo 2"))
        .andExpect(jsonPath("$.version").value(2));

    ArgumentCaptor<ActualizarTareaCommand> comando =
        ArgumentCaptor.forClass(ActualizarTareaCommand.class);
    verify(tareas).actualizar(eq(TAREA), comando.capture(), eq(1L), eq(actor));
    assertThat(comando.getValue().titulo()).isEqualTo("Ensayo 2");
    assertThat(comando.getValue().descripcion()).isNull();
    assertThat(comando.getValue().permiteEntregaTardia()).isTrue();
    assertThat(comando.getValue().rubrica()).isNull();

    mvc.perform(
            patch("/v1/tareas/{tareaId}", TAREA)
                .header("If-Match", "\"9\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Ensayo 2\"}"))
        .andExpect(status().isPreconditionFailed())
        .andExpect(jsonPath("$.code").value("ASG-VERSION-DESACTUALIZADA"));
  }

  @Test
  void anInvalidIfMatchHeaderIsRejectedBeforeCallingTheService() throws Exception {
    mvc.perform(
            patch("/v1/tareas/{tareaId}", TAREA)
                .header("If-Match", "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Ensayo 2\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("ASG-IF-MATCH"));

    mvc.perform(post("/v1/tareas/{tareaId}/publicacion", TAREA).header("If-Match", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("ASG-IF-MATCH"));
    verify(tareas, never()).actualizar(any(), any(), anyLong(), any());
    verify(tareas, never()).publicar(any(), anyLong(), any(), any());
  }

  @Test
  void publishingReturnsThePublishedAssignmentAndAcceptsAnIdempotencyKey() throws Exception {
    when(tareas.publicar(TAREA, 0L, "pub-1", actor))
        .thenReturn(new ResultadoTarea(tareaPublicada(), true));

    mvc.perform(
            post("/v1/tareas/{tareaId}/publicacion", TAREA)
                .header("If-Match", "\"0\"")
                .header("Idempotency-Key", "pub-1"))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", "\"1\""))
        .andExpect(jsonPath("$.estado").value("PUBLICADA"))
        .andExpect(jsonPath("$.publicadaEn").value("2026-09-01T12:00:00Z"));
  }

  @Test
  void overdueIsEvaluatedWithTheServerClockInTheInstitutionZone() throws Exception {
    reloj.set(Instant.parse("2026-09-10T02:00:00Z"));
    when(tareas.obtener(TAREA, actor)).thenReturn(tareaPublicada());

    mvc.perform(get("/v1/tareas/{tareaId}", TAREA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.vencida").value(true))
        .andExpect(jsonPath("$.venceEn").value("2026-09-10T02:00:00Z"))
        .andExpect(jsonPath("$.venceEnInstitucion").value("2026-09-09T21:00:00-05:00"));
  }

  @Test
  void anInvalidBodyAnswersBadRequestWithFieldErrors() throws Exception {
    mvc.perform(
            post("/v1/aulas/{aulaId}/tareas", AULA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"titulo\":\"\",\"puntajeMaximo\":\"xx\",\"venceEn\":\"2026-09-09T21:00:00-05:00\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("ASG-VALIDACION"))
        .andExpect(jsonPath("$.errors").isArray());
  }

  @Test
  void creationWithoutAnIdempotencyKeyCallsTheServiceAndReturnsCreated() throws Exception {
    when(tareas.crear(any(), eq(null), eq(actor)))
        .thenReturn(new ResultadoTarea(tareaPublicada(), true));

    mvc.perform(
            post("/v1/aulas/{aulaId}/tareas", AULA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"titulo\":\"Ensayo\",\"puntajeMaximo\":\"10\","
                        + "\"venceEn\":\"2026-09-09T21:00:00-05:00\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.estado").value("PUBLICADA"));

    verify(tareas).crear(any(), eq(null), eq(actor));
  }

  private Tarea tareaPublicada() {
    Rubrica rubrica =
        Rubrica.nueva(
            RUBRICA,
            List.of(
                new CriterioRubrica(CRITERIO_1, "Contenido", new BigDecimal("40")),
                new CriterioRubrica(CRITERIO_2, "Forma", new BigDecimal("60"))));
    return Tarea.nuevaBorrador(
            TAREA,
            TENANT,
            AULA,
            UNIDAD,
            "Ensayo 1",
            "Escriba un ensayo",
            new BigDecimal("10"),
            VENCE,
            false,
            DOCENTE,
            rubrica,
            AHORA)
        .publicar(DOCENTE, AHORA, AHORA);
  }

  private Tarea borrador() {
    return Tarea.nuevaBorrador(
        TAREA,
        TENANT,
        AULA,
        UNIDAD,
        "Ensayo 1",
        "Escriba un ensayo",
        new BigDecimal("10"),
        VENCE,
        false,
        DOCENTE,
        null,
        AHORA);
  }

  private static String cuerpoCrear(boolean borrador) {
    return """
        {
          "unidadId": "%s",
          "titulo": "Ensayo 1",
          "descripcion": "Escriba un ensayo",
          "puntajeMaximo": "10",
          "venceEn": "2026-09-09T21:00:00-05:00",
          "permiteEntregaTardia": false,
          "borrador": %s,
          "rubrica": {
            "criterios": [
              {"descripcion": "Contenido", "porcentaje": "40"},
              {"descripcion": "Forma", "porcentaje": "60"}
            ]
          }
        }
        """
        .formatted(UNIDAD, borrador);
  }
}
