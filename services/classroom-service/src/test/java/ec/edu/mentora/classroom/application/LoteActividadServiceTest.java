package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.out.ActividadHoraRepository;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The hourly batch publishes one event per closed classroom bucket. */
class LoteActividadServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID OTRO_TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000002");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID OTRA_AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a2");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:37:00Z");
  private static final Instant LIMITE = Instant.parse("2026-09-01T12:00:00Z");

  private final ActividadHoraRepository actividad = mock(ActividadHoraRepository.class);
  private final PublicadorActividad publicador = mock(PublicadorActividad.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final LoteActividadService servicio =
      new LoteActividadService(actividad, publicador, reloj);

  @BeforeEach
  void preparar() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
  }

  @Test
  void everyClosedBucketOfEveryTenantIsPublishedOnce() {
    ActividadHora uno = bucket(AULA, "2026-09-01T10:00:00Z");
    ActividadHora dos = bucket(OTRA_AULA, "2026-09-01T11:00:00Z");
    when(actividad.tenantsConActividad()).thenReturn(List.of(TENANT, OTRO_TENANT));
    when(actividad.pendientes(LIMITE)).thenReturn(List.of(uno, dos)).thenReturn(List.of());

    assertThat(servicio.publicarAhora()).isEqualTo(2);
    verify(publicador).publicar(TENANT, uno);
    verify(publicador).publicar(TENANT, dos);
  }

  @Test
  void theLimitIsTheStartOfTheCurrentHour() {
    when(actividad.tenantsConActividad()).thenReturn(List.of(TENANT));
    when(actividad.pendientes(LIMITE)).thenReturn(List.of());

    servicio.publicarAhora();

    verify(actividad).pendientes(LIMITE);
  }

  @Test
  void aTenantWithoutPendingBucketsPublishesNothing() {
    when(actividad.tenantsConActividad()).thenReturn(List.of(TENANT));
    when(actividad.pendientes(LIMITE)).thenReturn(List.of());

    assertThat(servicio.publicarAhora()).isZero();
    verifyNoInteractions(publicador);
  }

  @Test
  void theSecondRunDoesNotRepublishBecauseTheRepositoryReturnsNoPendingBuckets() {
    ActividadHora uno = bucket(AULA, "2026-09-01T10:00:00Z");
    when(actividad.tenantsConActividad()).thenReturn(List.of(TENANT));
    when(actividad.pendientes(LIMITE)).thenReturn(List.of(uno)).thenReturn(List.of());

    servicio.publicarAhora();
    servicio.publicarAhora();

    verify(publicador, times(1)).publicar(TENANT, uno);
  }

  private static ActividadHora bucket(UUID aulaId, String hora) {
    return new ActividadHora(
        aulaId, Instant.parse(hora), new ContadoresActividad(4, 1, 0, 2, 30), AHORA, false);
  }
}
