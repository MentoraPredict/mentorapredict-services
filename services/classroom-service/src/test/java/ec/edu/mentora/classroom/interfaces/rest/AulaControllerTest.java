package ec.edu.mentora.classroom.interfaces.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.classroom.application.AulaService;
import ec.edu.mentora.classroom.application.ResultadoAula;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.error.NotFoundException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** HTTP contract of the classroom endpoints. */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SuppressWarnings("NullAway") // Mockito matchers and the nullable teacher of the request.
class AulaControllerTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID ASIGNATURA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AulaService aulas = mock(AulaService.class);
  private final ActorProvider actores = mock(ActorProvider.class);
  private final Actor actor = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new AulaController(aulas, actores))
            .setControllerAdvice(new AulaExceptionHandler())
            .build();
    when(actores.actual()).thenReturn(actor);
  }

  @Test
  void creationReturnsCreated() throws Exception {
    when(aulas.crear(any(), eq("clave-1"), eq(actor)))
        .thenReturn(new ResultadoAula(aula(EstadoAula.ACTIVA), true));

    mvc.perform(
            post("/v1/aulas")
                .header("Idempotency-Key", "clave-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(AULA.toString()))
        .andExpect(jsonPath("$.estado").value("ACTIVA"))
        .andExpect(jsonPath("$.docenteId").value(DOCENTE.toString()));
  }

  @Test
  void aRepeatedRequestReturnsOk() throws Exception {
    when(aulas.crear(any(), eq("clave-1"), eq(actor)))
        .thenReturn(new ResultadoAula(aula(EstadoAula.ACTIVA), false));

    mvc.perform(
            post("/v1/aulas")
                .header("Idempotency-Key", "clave-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(AULA.toString()));
  }

  @Test
  void listingReturnsTheVisibleClassrooms() throws Exception {
    when(aulas.listar(eq(2026), eq(actor))).thenReturn(List.of(aula(EstadoAula.ACTIVA)));

    mvc.perform(get("/v1/aulas").param("anioLectivo", "2026"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(AULA.toString()));
  }

  @Test
  void readingAMissingClassroomReturnsNotFound() throws Exception {
    when(aulas.obtener(AULA, actor)).thenThrow(new NotFoundException("AUL-404", "missing"));

    mvc.perform(get("/v1/aulas/{aulaId}", AULA))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("AUL-404"));
  }

  @Test
  void closingReturnsTheClosedClassroom() throws Exception {
    when(aulas.cerrar(AULA, actor)).thenReturn(aula(EstadoAula.ARCHIVADA));

    mvc.perform(post("/v1/aulas/{aulaId}/cierre", AULA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("ARCHIVADA"));
  }

  private static Aula aula(EstadoAula estado) {
    return new Aula(
        AULA,
        2026,
        PARALELO,
        ASIGNATURA,
        DOCENTE,
        "Matemáticas 2A",
        "MAT-2A",
        estado,
        AHORA,
        AHORA);
  }

  private static String cuerpo() {
    return """
        {
          "anioLectivo": 2026,
          "paraleloId": "%s",
          "asignaturaId": "%s",
          "nombre": "Matemáticas 2A",
          "codigo": "MAT-2A"
        }
        """
        .formatted(PARALELO, ASIGNATURA);
  }
}
