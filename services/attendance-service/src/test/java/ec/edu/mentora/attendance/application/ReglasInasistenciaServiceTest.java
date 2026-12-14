package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AuditPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.ReglasInasistenciaPort;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class ReglasInasistenciaServiceTest {
  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID ACTOR = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private final ReglasInasistenciaPort repositorio = mock(ReglasInasistenciaPort.class);
  private final AuditPort auditoria = mock(AuditPort.class);
  private final ContextoAsistencia contexto = mock(ContextoAsistencia.class);
  private final AutorizacionAsistencia autorizacion = mock(AutorizacionAsistencia.class);
  private final Actor actor = new Actor(ACTOR, TENANT, Set.of(Role.ADMINISTRATOR));

  @BeforeEach
  void setUp() {
    when(contexto.autorizacion()).thenReturn(autorizacion);
    when(contexto.actor(any())).thenReturn(actor);
    when(contexto.now()).thenReturn(NOW);
  }

  private ReglasInasistenciaService service() {
    return new ReglasInasistenciaService(repositorio, auditoria, contexto);
  }

  @Test
  void readingTheRulesReturnsTheStoredConfiguration() {
    ReglaInasistencia stored = new ReglaInasistencia(TENANT, 5, 4, 90, 75, 7L, NOW, ACTOR);
    when(repositorio.buscar()).thenReturn(Optional.of(stored));

    assertThat(service().obtener(TENANT)).isSameAs(stored);
    verify(autorizacion).exigirLecturaDeReglas(actor);
  }

  @Test
  void readingTheRulesWithoutAStoredConfigurationReturnsTheDefaults() {
    when(repositorio.buscar()).thenReturn(Optional.empty());

    ReglaInasistencia reglas = service().obtener(null);

    assertThat(reglas.tenantId()).isEqualTo(TENANT);
    assertThat(reglas.version()).isZero();
    assertThat(reglas.diasCorreccion()).isEqualTo(3);
    assertThat(reglas.diasFaltaConsecutiva()).isEqualTo(3);
    assertThat(reglas.umbralPreaviso()).isEqualTo(85);
    assertThat(reglas.umbralCritico()).isEqualTo(70);
    verify(autorizacion).exigirLecturaDeReglas(actor);
  }

  @Test
  void updatingTheRulesStoresTheNewValuesWithTheExpectedVersionAndAudits() {
    ActualizarReglasCommand comando = new ActualizarReglasCommand(4, 5, 90, 75, 2L);
    ReglaInasistencia saved = new ReglaInasistencia(TENANT, 4, 5, 90, 75, 3L, NOW, ACTOR);
    when(repositorio.guardar(any(ReglaInasistencia.class), eq(2L))).thenReturn(saved);

    assertThat(service().actualizar(TENANT, comando)).isSameAs(saved);

    ArgumentCaptor<ReglaInasistencia> captor = ArgumentCaptor.forClass(ReglaInasistencia.class);
    verify(repositorio).guardar(captor.capture(), eq(2L));
    assertThat(captor.getValue().diasCorreccion()).isEqualTo(4);
    assertThat(captor.getValue().diasFaltaConsecutiva()).isEqualTo(5);
    assertThat(captor.getValue().umbralPreaviso()).isEqualTo(90);
    assertThat(captor.getValue().umbralCritico()).isEqualTo(75);
    assertThat(captor.getValue().actualizadaPor()).isEqualTo(ACTOR);
    ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
    verify(auditoria).record(audit.capture());
    assertThat(audit.getValue().action()).isEqualTo("ATTENDANCE_RULES_UPDATED");
  }

  @Test
  void anActorWithoutAdministrationRightsCannotUpdateTheRules() {
    doThrow(new SecurityException("not an administrator"))
        .when(autorizacion)
        .exigirActualizacionDeReglas(actor);

    assertThatThrownBy(
            () -> service().actualizar(TENANT, new ActualizarReglasCommand(3, 3, 85, 70, 0L)))
        .isInstanceOf(SecurityException.class);

    verify(repositorio, never()).guardar(any(ReglaInasistencia.class), anyLong());
  }
}
