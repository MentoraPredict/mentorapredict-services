package ec.edu.mentora.classroom.interfaces.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.classroom.application.MiembroAulaService;
import ec.edu.mentora.classroom.application.ResultadoMiembro;
import ec.edu.mentora.classroom.application.port.out.ActorProvider;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.domain.EstadoMiembro;
import ec.edu.mentora.classroom.domain.MiembroAula;
import ec.edu.mentora.classroom.domain.RolMiembro;
import ec.edu.mentora.platform.error.ConflictException;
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

/** HTTP contract of the classroom membership endpoints. */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SuppressWarnings("NullAway") // Mockito matchers and the nullable display name of the request.
class MiembroControllerTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final MiembroAulaService miembros = mock(MiembroAulaService.class);
  private final ActorProvider actores = mock(ActorProvider.class);
  private final Actor actor = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private MockMvc mvc;

  @BeforeEach
  void preparar() {
    mvc =
        MockMvcBuilders.standaloneSetup(new MiembroController(miembros, actores))
            .setControllerAdvice(new AulaExceptionHandler())
            .build();
    when(actores.actual()).thenReturn(actor);
  }

  @Test
  void enrollingANewStudentReturnsCreated() throws Exception {
    when(miembros.matricular(AULA, ESTUDIANTE, "Ana", actor))
        .thenReturn(new ResultadoMiembro(miembro(EstadoMiembro.ACTIVO), true));

    mvc.perform(
            post("/v1/aulas/{aulaId}/miembros", AULA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.usuarioId").value(ESTUDIANTE.toString()))
        .andExpect(jsonPath("$.estado").value("ACTIVO"));
  }

  @Test
  void enrollingAnActiveStudentReturnsOk() throws Exception {
    when(miembros.matricular(AULA, ESTUDIANTE, "Ana", actor))
        .thenReturn(new ResultadoMiembro(miembro(EstadoMiembro.ACTIVO), false));

    mvc.perform(
            post("/v1/aulas/{aulaId}/miembros", AULA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo()))
        .andExpect(status().isOk());
  }

  @Test
  void aClosedClassroomReturnsConflict() throws Exception {
    when(miembros.matricular(eq(AULA), eq(ESTUDIANTE), any(), eq(actor)))
        .thenThrow(new ConflictException("AUL-AULA-CERRADA", "closed"));

    mvc.perform(
            post("/v1/aulas/{aulaId}/miembros", AULA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("AUL-AULA-CERRADA"));
  }

  @Test
  void withdrawingReturnsTheWithdrawnMember() throws Exception {
    when(miembros.retirar(AULA, ESTUDIANTE, actor)).thenReturn(miembro(EstadoMiembro.RETIRADO));

    mvc.perform(delete("/v1/aulas/{aulaId}/miembros/{estudianteId}", AULA, ESTUDIANTE))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("RETIRADO"));
  }

  @Test
  void listingReturnsTheActiveMembers() throws Exception {
    when(miembros.listar(AULA, actor)).thenReturn(List.of(miembro(EstadoMiembro.ACTIVO)));

    mvc.perform(get("/v1/aulas/{aulaId}/miembros", AULA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].usuarioId").value(ESTUDIANTE.toString()));
  }

  private static MiembroAula miembro(EstadoMiembro estado) {
    return new MiembroAula(
        AULA,
        ESTUDIANTE,
        RolMiembro.ESTUDIANTE,
        estado,
        "Ana",
        AHORA,
        estado == EstadoMiembro.RETIRADO ? AHORA : null);
  }

  private static String cuerpo() {
    return """
        {
          "estudianteId": "%s",
          "nombreVisible": "Ana"
        }
        """
        .formatted(ESTUDIANTE);
  }
}
