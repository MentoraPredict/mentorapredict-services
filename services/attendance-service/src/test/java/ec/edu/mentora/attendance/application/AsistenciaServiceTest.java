package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.EventoOutboxPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AsistenciaServiceTest {

  private static final Instant SERVER_NOW = Instant.parse("2026-11-30T18:30:00Z");
  private static final UUID TENANT_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID SESSION_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID CLASSROOM_ID = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID STUDENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000004");

  @Mock private AsistenciaRepositoryPort repository;
  @Mock private EventoOutboxPort outbox;
  @Mock private IdGenerator ids;

  private AsistenciaService service;

  @BeforeEach
  void setUp() {
    Clock fixedClock = Clock.fixed(SERVER_NOW, ZoneOffset.UTC);
    ClockProvider clockProvider = () -> fixedClock;
    when(ids.newId()).thenReturn(SESSION_ID);
    service = new AsistenciaService(repository, outbox, clockProvider, ids);
  }

  @Test
  void usesServerClockWhenOpeningASession() {
    when(repository.abrirSesion(any(SesionAsistencia.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    SesionAsistencia created =
        service.abrirSesion(TENANT_ID, CLASSROOM_ID, LocalDate.parse("2026-11-30"));

    assertThat(created.abiertaEn()).isEqualTo(SERVER_NOW);
    verify(repository).establecerTenant(TENANT_ID);
    verify(outbox)
        .guardar(
            eq(TENANT_ID),
            any(UUID.class),
            eq("SesionAsistencia"),
            eq(SESSION_ID),
            eq("SesionAbierta"),
            eq(SERVER_NOW),
            anyMap());
  }

  @Test
  void usesServerClockWhenRegisteringAttendance() {
    when(repository.registrar(any(RegistroAsistencia.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    RegistroAsistencia created =
        service.registrar(TENANT_ID, SESSION_ID, STUDENT_ID, EstadoAsistencia.PRESENTE);

    assertThat(created.registradaEn()).isEqualTo(SERVER_NOW);
    verify(repository).bloquearSesionAbierta(SESSION_ID);
    verify(outbox)
        .guardar(
            eq(TENANT_ID),
            any(UUID.class),
            eq("SesionAsistencia"),
            eq(SESSION_ID),
            eq("AsistenciaRegistrada"),
            eq(SERVER_NOW),
            anyMap());
  }

  @Test
  void repeatedCloseEmitsTheClosedEventOnlyOnce() {
    SesionAsistencia closed =
        new SesionAsistencia(
            SESSION_ID,
            TENANT_ID,
            CLASSROOM_ID,
            LocalDate.parse("2026-11-30"),
            SesionAsistencia.EstadoSesion.CERRADA,
            SERVER_NOW.minusSeconds(3600),
            SERVER_NOW);
    when(repository.cerrarSesion(SESSION_ID, SERVER_NOW)).thenReturn(true, false);
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(closed);

    service.cerrarSesion(TENANT_ID, SESSION_ID);
    service.cerrarSesion(TENANT_ID, SESSION_ID);

    verify(outbox, times(1))
        .guardar(
            eq(TENANT_ID),
            any(UUID.class),
            eq("SesionAsistencia"),
            eq(SESSION_ID),
            eq("SesionCerrada"),
            eq(SERVER_NOW),
            anyMap());
  }
}
