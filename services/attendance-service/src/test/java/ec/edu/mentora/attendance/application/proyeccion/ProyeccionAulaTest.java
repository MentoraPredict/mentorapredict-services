package ec.edu.mentora.attendance.application.proyeccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.evento.AulaCreada;
import ec.edu.mentora.attendance.application.evento.ConsumidorAtt;
import ec.edu.mentora.attendance.application.evento.EstudianteMatriculado;
import ec.edu.mentora.attendance.application.evento.EstudianteRetirado;
import ec.edu.mentora.attendance.application.evento.EventoCabecera;
import ec.edu.mentora.attendance.application.evento.VinculoRepresentanteCreado;
import ec.edu.mentora.attendance.application.evento.VinculoRepresentanteRevocado;
import ec.edu.mentora.attendance.application.port.out.ProyeccionRelaciones;
import ec.edu.mentora.attendance.application.port.out.RegistroEventos;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class ProyeccionAulaTest {

  private static final UUID AULA = UUID.fromString("00000000-0000-4000-8000-000000000011");
  private static final UUID DOCENTE = UUID.fromString("00000000-0000-4000-8000-000000000012");
  private static final UUID ESTUDIANTE = UUID.fromString("00000000-0000-4000-8000-000000000013");
  private static final UUID MATRICULA = UUID.fromString("00000000-0000-4000-8000-000000000014");
  private static final UUID VINCULO = UUID.fromString("00000000-0000-4000-8000-000000000015");
  private static final UUID REPRESENTANTE = UUID.fromString("00000000-0000-4000-8000-000000000016");
  private static final Instant OCURRIDO = Instant.parse("2026-11-30T12:00:00Z");

  private final RegistroEventos registro = mock(RegistroEventos.class);
  private final ProyeccionRelaciones proyeccion = mock(ProyeccionRelaciones.class);

  private final ProyectarAula aulas = new ProyectarAula(registro, proyeccion);
  private final ProyectarVinculo vinculos = new ProyectarVinculo(registro, proyeccion);

  @Test
  void creatingTheClassroomAddsTheAssignedTeacher() {
    EventoCabecera cabecera = cabecera("AulaCreada");
    when(registro.registrar(cabecera, ConsumidorAtt.AULA)).thenReturn(true);

    boolean aplicado =
        aulas.crear(cabecera, new AulaCreada(AULA, DOCENTE, OCURRIDO.toEpochMilli()));

    assertThat(aplicado).isTrue();
    verify(proyeccion).docenteDeAula(AULA, DOCENTE, OCURRIDO);
  }

  @Test
  void enrollingAndWithdrawingTheStudentUpdatesTheProjection() {
    EventoCabecera alta = cabecera("EstudianteMatriculado");
    EventoCabecera baja = cabecera("EstudianteRetirado");
    when(registro.registrar(alta, ConsumidorAtt.AULA)).thenReturn(true);
    when(registro.registrar(baja, ConsumidorAtt.AULA)).thenReturn(true);

    aulas.matricular(
        alta, new EstudianteMatriculado(AULA, ESTUDIANTE, MATRICULA, OCURRIDO.toEpochMilli()));
    aulas.retirar(
        baja,
        new EstudianteRetirado(
            AULA, ESTUDIANTE, MATRICULA, OCURRIDO.plusSeconds(60).toEpochMilli()));

    verify(proyeccion).matricular(AULA, ESTUDIANTE, OCURRIDO);
    verify(proyeccion).retirar(AULA, ESTUDIANTE, OCURRIDO.plusSeconds(60));
  }

  @Test
  void aDuplicatedEventIsIgnoredAndChangesNothing() {
    EventoCabecera cabecera = cabecera("EstudianteMatriculado");
    when(registro.registrar(cabecera, ConsumidorAtt.AULA)).thenReturn(false);

    boolean aplicado =
        aulas.matricular(
            cabecera,
            new EstudianteMatriculado(AULA, ESTUDIANTE, MATRICULA, OCURRIDO.toEpochMilli()));

    assertThat(aplicado).isFalse();
    verifyNoInteractions(proyeccion);
  }

  @Test
  void creatingAndRevokingTheRepresentativeLinkUpdatesTheProjection() {
    EventoCabecera alta = cabecera("VinculoRepresentanteCreado");
    EventoCabecera baja = cabecera("VinculoRepresentanteRevocado");
    when(registro.registrar(alta, ConsumidorAtt.PERSONA)).thenReturn(true);
    when(registro.registrar(baja, ConsumidorAtt.PERSONA)).thenReturn(true);

    vinculos.crear(
        alta, new VinculoRepresentanteCreado(VINCULO, REPRESENTANTE, ESTUDIANTE, "MADRE"));
    vinculos.revocar(
        baja, new VinculoRepresentanteRevocado(VINCULO, REPRESENTANTE, ESTUDIANTE, "RETIRO"));

    verify(proyeccion).vincular(VINCULO, REPRESENTANTE, ESTUDIANTE, OCURRIDO);
    verify(proyeccion).revocarVinculo(VINCULO, REPRESENTANTE, ESTUDIANTE, OCURRIDO);
  }

  @Test
  void aDuplicatedLinkEventIsIgnored() {
    EventoCabecera cabecera = cabecera("VinculoRepresentanteRevocado");
    when(registro.registrar(cabecera, ConsumidorAtt.PERSONA)).thenReturn(false);

    boolean aplicado =
        vinculos.revocar(
            cabecera, new VinculoRepresentanteRevocado(VINCULO, REPRESENTANTE, ESTUDIANTE, null));

    assertThat(aplicado).isFalse();
    verify(proyeccion, never()).revocarVinculo(VINCULO, REPRESENTANTE, ESTUDIANTE, OCURRIDO);
  }

  private static EventoCabecera cabecera(String tipo) {
    return new EventoCabecera(
        UUID.fromString("00000000-0000-4000-8000-0000000000ff"),
        tipo,
        UUID.fromString("00000000-0000-4000-8000-000000000001"),
        "correlacion-1",
        OCURRIDO);
  }
}
