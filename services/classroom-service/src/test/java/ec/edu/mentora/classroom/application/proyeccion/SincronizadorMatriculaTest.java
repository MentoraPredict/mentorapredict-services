package ec.edu.mentora.classroom.application.proyeccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.evento.CambioMatricula;
import ec.edu.mentora.classroom.application.evento.EstadoMatricula;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.MatriculaProyeccion;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import ec.edu.mentora.classroom.domain.RolMiembro;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SincronizadorMatriculaTest {

  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final Instant OCURRIDO = Instant.parse("2026-09-01T12:00:00Z");

  private final MatriculaProyeccion matriculas = mock(MatriculaProyeccion.class);
  private final AulaProyeccion aulas = mock(AulaProyeccion.class);
  private final MiembroProyeccion miembros = mock(MiembroProyeccion.class);
  private final SincronizadorMatricula sincronizador =
      new SincronizadorMatricula(matriculas, aulas, miembros);

  @Test
  void aLateCancellationNeverUndoesANewerConfirmation() {
    CambioMatricula viejaAnulacion =
        new CambioMatricula(ESTUDIANTE, PARALELO, EstadoMatricula.ANULADA, null, OCURRIDO);
    when(matriculas.aplicar(viejaAnulacion)).thenReturn(EstadoMatricula.CONFIRMADA);
    when(aulas.listarPorParalelo(PARALELO)).thenReturn(List.of(AULA));

    assertThat(sincronizador.aplicar(viejaAnulacion)).isEqualTo(EstadoMatricula.CONFIRMADA);

    verify(miembros).activar(AULA, ESTUDIANTE, RolMiembro.ESTUDIANTE, null);
    verify(miembros, never()).retirar(any(), any());
  }

  @Test
  void aConfirmationAddsTheStudentWithTheProjectedName() {
    CambioMatricula confirmacion =
        new CambioMatricula(
            ESTUDIANTE, PARALELO, EstadoMatricula.CONFIRMADA, "Ana Torres", OCURRIDO);
    when(matriculas.aplicar(confirmacion)).thenReturn(EstadoMatricula.CONFIRMADA);
    when(aulas.listarPorParalelo(PARALELO)).thenReturn(List.of(AULA));

    sincronizador.aplicar(confirmacion);

    verify(miembros).activar(AULA, ESTUDIANTE, RolMiembro.ESTUDIANTE, "Ana Torres");
    verify(miembros, never()).retirar(any(), any());
  }

  @Test
  void aCancellationRemovesTheStudentFromEveryClassroom() {
    CambioMatricula anulacion =
        new CambioMatricula(ESTUDIANTE, PARALELO, EstadoMatricula.ANULADA, null, OCURRIDO);
    when(matriculas.aplicar(anulacion)).thenReturn(EstadoMatricula.ANULADA);
    when(aulas.listarPorParalelo(PARALELO)).thenReturn(List.of(AULA));

    assertThat(sincronizador.aplicar(anulacion)).isEqualTo(EstadoMatricula.ANULADA);

    verify(miembros).retirar(AULA, ESTUDIANTE);
    verify(miembros, never()).activar(any(), any(), any(), any());
  }
}
