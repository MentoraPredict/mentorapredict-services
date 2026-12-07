package ec.edu.mentora.classroom.application.proyeccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.evento.CambioMatricula;
import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EstadoMatricula;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.MatriculaAnulada;
import ec.edu.mentora.classroom.application.evento.MatriculaConfirmada;
import ec.edu.mentora.classroom.application.evento.TrasladoCompletado;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProyectarMatriculaTest {

  private static final UUID EVENT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID PARALELO_NUEVO =
      UUID.fromString("0190f2b4-0000-7000-8000-0000000000c2");
  private static final Instant OCURRIDO = Instant.parse("2026-09-01T12:00:00Z");

  private final RegistroEventos registro = mock(RegistroEventos.class);
  private final SincronizadorMatricula sincronizador = mock(SincronizadorMatricula.class);
  private final BitacoraProyeccion bitacora = mock(BitacoraProyeccion.class);
  private final ProyectarMatricula handler =
      new ProyectarMatricula(registro, sincronizador, bitacora);
  private final EventoCabecera cabecera =
      new EventoCabecera(EVENT, "MatriculaConfirmada", TENANT, "corr-1", OCURRIDO);

  @Test
  void confirmationAddsTheStudentToTheSection() {
    when(registro.registrar(cabecera, ConsumidorAul.MATRICULA)).thenReturn(true);

    assertThat(
            handler.confirmada(
                cabecera, new MatriculaConfirmada(EVENT, ESTUDIANTE, PARALELO, "Ana Torres")))
        .isTrue();

    ArgumentCaptor<CambioMatricula> captor = ArgumentCaptor.forClass(CambioMatricula.class);
    verify(sincronizador).aplicar(captor.capture());
    assertThat(captor.getValue().estado()).isEqualTo(EstadoMatricula.CONFIRMADA);
    assertThat(captor.getValue().paraleloId()).isEqualTo(PARALELO);
    verify(bitacora).proyectado(eq(cabecera), anyString());
  }

  @Test
  void cancellationRemovesTheStudentFromTheSection() {
    when(registro.registrar(cabecera, ConsumidorAul.MATRICULA)).thenReturn(true);

    assertThat(
            handler.anulada(cabecera, new MatriculaAnulada(EVENT, ESTUDIANTE, PARALELO, "retiro")))
        .isTrue();

    ArgumentCaptor<CambioMatricula> captor = ArgumentCaptor.forClass(CambioMatricula.class);
    verify(sincronizador).aplicar(captor.capture());
    assertThat(captor.getValue().estado()).isEqualTo(EstadoMatricula.ANULADA);
  }

  @Test
  void transferLeavesTheOldSectionAndJoinsTheNewOne() {
    when(registro.registrar(cabecera, ConsumidorAul.MATRICULA)).thenReturn(true);

    assertThat(
            handler.traslado(
                cabecera,
                new TrasladoCompletado(EVENT, ESTUDIANTE, PARALELO, PARALELO_NUEVO, "Ana")))
        .isTrue();

    ArgumentCaptor<CambioMatricula> captor = ArgumentCaptor.forClass(CambioMatricula.class);
    verify(sincronizador, org.mockito.Mockito.times(2)).aplicar(captor.capture());
    List<CambioMatricula> cambios = captor.getAllValues();
    assertThat(cambios.get(0).estado()).isEqualTo(EstadoMatricula.ANULADA);
    assertThat(cambios.get(0).paraleloId()).isEqualTo(PARALELO);
    assertThat(cambios.get(1).estado()).isEqualTo(EstadoMatricula.CONFIRMADA);
    assertThat(cambios.get(1).paraleloId()).isEqualTo(PARALELO_NUEVO);
  }

  @Test
  void aDuplicateEventChangesNothing() {
    when(registro.registrar(cabecera, ConsumidorAul.MATRICULA)).thenReturn(false);

    assertThat(
            handler.confirmada(
                cabecera, new MatriculaConfirmada(EVENT, ESTUDIANTE, PARALELO, "Ana Torres")))
        .isFalse();

    verifyNoInteractions(sincronizador);
    verify(bitacora).duplicado("Matricula", cabecera);
  }
}
