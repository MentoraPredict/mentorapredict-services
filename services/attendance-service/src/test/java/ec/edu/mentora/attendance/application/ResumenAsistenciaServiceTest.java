package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort;
import ec.edu.mentora.attendance.application.port.out.ReglasInasistenciaPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class ResumenAsistenciaServiceTest {
  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID ACTOR = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID OTHER_STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final UUID THIRD_STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000005");
  private static final UUID AULA = UUID.fromString("00000000-0000-4000-8000-000000000006");
  private static final LocalDate DESDE = LocalDate.parse("2026-11-01");
  private static final LocalDate HASTA = LocalDate.parse("2026-11-30");
  private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

  private final AsistenciaRepositoryPort repositorio = mock(AsistenciaRepositoryPort.class);
  private final ReglasInasistenciaPort reglas = mock(ReglasInasistenciaPort.class);
  private final AuditPort auditoria = mock(AuditPort.class);
  private final ContextoAsistencia contexto = mock(ContextoAsistencia.class);
  private final AutorizacionAsistencia autorizacion = mock(AutorizacionAsistencia.class);
  private final Actor actor = new Actor(ACTOR, TENANT, Set.of(Role.TEACHER));

  @BeforeEach
  void setUp() {
    when(contexto.autorizacion()).thenReturn(autorizacion);
    when(contexto.actor(any())).thenReturn(actor);
    when(contexto.now()).thenReturn(NOW);
    when(reglas.buscar()).thenReturn(Optional.empty());
  }

  private ResumenAsistenciaService service() {
    return new ResumenAsistenciaService(repositorio, reglas, auditoria, contexto);
  }

  @Test
  void theSummaryCountsEveryStateAndComputesTheAttendancePercentage() {
    when(repositorio.listarPorEstudiante(any()))
        .thenReturn(
            List.of(
                registro(STUDENT, EstadoAsistencia.FALTA_INJUSTIFICADA, NOW.minusSeconds(500)),
                registro(STUDENT, EstadoAsistencia.FALTA_JUSTIFICADA, NOW.minusSeconds(400)),
                registro(STUDENT, EstadoAsistencia.PRESENTE, NOW.minusSeconds(300)),
                registro(STUDENT, EstadoAsistencia.PRESENTE, NOW.minusSeconds(200)),
                registro(STUDENT, EstadoAsistencia.ATRASO, NOW.minusSeconds(100))));

    ResumenAsistencia resumen =
        service().obtener(TENANT, new ConsultaResumenComando(STUDENT, AULA, DESDE, HASTA));

    assertThat(resumen.totalRegistros()).isEqualTo(5);
    assertThat(resumen.presentes()).isEqualTo(2);
    assertThat(resumen.atrasos()).isEqualTo(1);
    assertThat(resumen.faltasJustificadas()).isEqualTo(1);
    assertThat(resumen.faltasInjustificadas()).isEqualTo(1);
    assertThat(resumen.permisos()).isZero();
    assertThat(resumen.porcentajeAsistencia()).isEqualTo(80);
    assertThat(resumen.faltasConsecutivas()).isZero();
    assertThat(resumen.preaviso()).isTrue();
    assertThat(resumen.critico()).isFalse();
    assertThat(resumen.alertaAusentismo()).isFalse();
    verify(autorizacion).exigirLecturaDeEstudiante(actor, STUDENT);
  }

  @Test
  void aRangeWithoutRecordsReportsFullAttendanceAndNoAlerts() {
    when(repositorio.listarPorEstudiante(any())).thenReturn(List.of());

    ResumenAsistencia resumen =
        service().obtener(TENANT, new ConsultaResumenComando(STUDENT, null, DESDE, HASTA));

    assertThat(resumen.totalRegistros()).isZero();
    assertThat(resumen.porcentajeAsistencia()).isEqualTo(100);
    assertThat(resumen.preaviso()).isFalse();
    assertThat(resumen.critico()).isFalse();
    assertThat(resumen.alertaAusentismo()).isFalse();
  }

  @Test
  void theSummaryCountsTheUnjustifiedAbsencesTrailingTheLatestRecord() {
    when(repositorio.listarPorEstudiante(any()))
        .thenReturn(
            List.of(
                registro(STUDENT, EstadoAsistencia.PRESENTE, NOW.minusSeconds(400)),
                registro(STUDENT, EstadoAsistencia.FALTA_INJUSTIFICADA, NOW.minusSeconds(300)),
                registro(STUDENT, EstadoAsistencia.FALTA_INJUSTIFICADA, NOW.minusSeconds(200)),
                registro(STUDENT, EstadoAsistencia.FALTA_INJUSTIFICADA, NOW.minusSeconds(100))));

    ResumenAsistencia resumen =
        service().obtener(TENANT, new ConsultaResumenComando(STUDENT, AULA, DESDE, HASTA));

    assertThat(resumen.faltasConsecutivas()).isEqualTo(3);
    assertThat(resumen.alertaAusentismo()).isTrue();
  }

  @Test
  void listingByClassroomPaginatesByStudentAndReturnsTheLastIdentifierAsCursor() {
    when(repositorio.listarPorAula(any()))
        .thenReturn(
            List.of(
                registro(STUDENT, EstadoAsistencia.PRESENTE, NOW.minusSeconds(100)),
                registro(OTHER_STUDENT, EstadoAsistencia.ATRASO, NOW.minusSeconds(100)),
                registro(THIRD_STUDENT, EstadoAsistencia.PRESENTE, NOW.minusSeconds(100))));

    PaginaResumenes pagina =
        service().listar(TENANT, new ListaResumenComando(null, AULA, DESDE, HASTA, 2, null));

    assertThat(pagina.resumenes()).hasSize(2);
    assertThat(pagina.resumenes().get(0).estudianteId()).isEqualTo(STUDENT);
    assertThat(pagina.resumenes().get(1).estudianteId()).isEqualTo(OTHER_STUDENT);
    assertThat(pagina.siguiente()).isEqualTo(OTHER_STUDENT.toString());
  }

  @Test
  void listingWithoutAStudentOrAClassroomIsRejected() {
    assertThatThrownBy(
            () ->
                service()
                    .listar(TENANT, new ListaResumenComando(null, null, DESDE, HASTA, 20, null)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void readingTheSummaryOfAnotherStudentIsDeniedByTheAttendanceService() {
    doThrow(new SecurityException("not related to the student"))
        .when(autorizacion)
        .exigirLecturaDeEstudiante(actor, STUDENT);

    assertThatThrownBy(
            () ->
                service().obtener(TENANT, new ConsultaResumenComando(STUDENT, AULA, DESDE, HASTA)))
        .isInstanceOf(SecurityException.class);
  }

  private static RegistroAsistencia registro(
      UUID estudianteId, EstadoAsistencia estado, Instant registradaEn) {
    return new RegistroAsistencia(
        UUID.randomUUID(),
        TENANT,
        UUID.fromString("00000000-0000-4000-8000-0000000000ff"),
        estudianteId,
        estado,
        registradaEn);
  }
}
