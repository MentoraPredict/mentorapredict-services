package ec.edu.mentora.classroom.application.proyeccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.evento.AsignacionDocente;
import ec.edu.mentora.classroom.application.evento.DistributivoPublicado;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.DocenteProyeccion;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreadorAulasTest {

  private static final UUID ANIO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID ASIGNATURA_1 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID ASIGNATURA_2 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d2");
  private static final UUID ASIGNATURA_3 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d3");
  private static final UUID DOCENTE_1 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID DOCENTE_2 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID DOCENTE_3 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e3");

  private final AulaProyeccion aulas = mock(AulaProyeccion.class);
  private final DocenteProyeccion docentes = mock(DocenteProyeccion.class);
  private final MiembroProyeccion miembros = mock(MiembroProyeccion.class);
  private final CreadorAulas creador = new CreadorAulas(aulas, docentes, miembros);

  @BeforeEach
  void devolverElIdentificadorPropuesto() {
    when(aulas.crear(any()))
        .thenAnswer(invocacion -> invocacion.getArgument(0, AulaDistribuida.class).id());
  }

  @Test
  void threeSubjectsCreateThreeClassroomsWithTheirTitularTeacher() {
    List<UUID> ids = creador.crear(distributivo());

    assertThat(ids).hasSize(3).doesNotHaveDuplicates();
    verify(aulas, times(3)).crear(any());
    verify(docentes, times(3)).asignarTitular(any(), any());
    verify(miembros, times(3)).activar(any(), any(), eq(RolMiembro.DOCENTE), isNull());
  }

  @Test
  void theSameDistributionAlwaysProducesTheSameClassrooms() {
    assertThat(creador.crear(distributivo()))
        .containsExactlyElementsOf(creador.crear(distributivo()));
  }

  @Test
  void anExistingClassroomKeepsTheIdentifierTheRepositoryReturned() {
    UUID existente = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
    doReturn(existente).when(aulas).crear(any());

    assertThat(creador.crear(distributivo())).containsOnly(existente);
    verify(docentes, times(3)).asignarTitular(eq(existente), any());
  }

  private static DistributivoPublicado distributivo() {
    return new DistributivoPublicado(
        ANIO,
        2026,
        PARALELO,
        "2A",
        List.of(
            new AsignacionDocente(ASIGNATURA_1, "Matematicas", DOCENTE_1),
            new AsignacionDocente(ASIGNATURA_2, "Fisica", DOCENTE_2),
            new AsignacionDocente(ASIGNATURA_3, "Quimica", DOCENTE_3)));
  }
}
