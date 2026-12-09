package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.RelacionAcademicaPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class AutorizacionAsistenciaTest {
  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID TEACHER = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final UUID OTHER_STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000005");
  private static final UUID REPRESENTATIVE =
      UUID.fromString("00000000-0000-4000-8000-000000000006");

  private final RelacionAcademicaPort relaciones = mock(RelacionAcademicaPort.class);
  private final AutorizacionAsistencia autorizacion = new AutorizacionAsistencia(relaciones);

  @Test
  void onlyTheTeacherAssignedToTheClassroomCanManageIt() {
    when(relaciones.docenteAsignado(AULA, TEACHER)).thenReturn(true);

    autorizacion.exigirDocenteDeAula(actor(TEACHER, Role.TEACHER), AULA);

    assertThatThrownBy(
            () -> autorizacion.exigirDocenteDeAula(actor(UUID.randomUUID(), Role.TEACHER), AULA))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void cannotRecordAStudentThatIsNotEnrolledInTheClassroom() {
    when(relaciones.docenteAsignado(AULA, TEACHER)).thenReturn(true);
    when(relaciones.estudianteMatriculado(AULA, STUDENT)).thenReturn(false);

    assertThatThrownBy(
            () ->
                autorizacion.exigirRegistroDeAsistencia(
                    actor(TEACHER, Role.TEACHER), AULA, STUDENT))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void studentOnlySeesTheirOwnAttendanceRecords() {
    List<RegistroAsistencia> records = List.of(record(STUDENT), record(OTHER_STUDENT));

    List<RegistroAsistencia> visible = autorizacion.visibles(actor(STUDENT, Role.STUDENT), records);

    assertThat(visible).extracting(RegistroAsistencia::estudianteId).containsExactly(STUDENT);
  }

  @Test
  void representativeOnlySeesLinkedStudents() {
    when(relaciones.estudiantesRepresentados(REPRESENTATIVE)).thenReturn(Set.of(STUDENT));
    List<RegistroAsistencia> records = List.of(record(STUDENT), record(OTHER_STUDENT));

    List<RegistroAsistencia> visible =
        autorizacion.visibles(actor(REPRESENTATIVE, Role.REPRESENTATIVE), records);

    assertThat(visible).extracting(RegistroAsistencia::estudianteId).containsExactly(STUDENT);
  }

  @Test
  void inspectorHasReadOnlyInstitutionalAccess() {
    List<RegistroAsistencia> records = List.of(record(STUDENT), record(OTHER_STUDENT));

    List<RegistroAsistencia> visible =
        autorizacion.visibles(actor(UUID.randomUUID(), Role.INSPECTOR), records);

    assertThat(visible).hasSize(2);
  }

  @Test
  void authorityCannotDecideAJustification() {
    assertThatThrownBy(
            () -> autorizacion.exigirDecision(actor(UUID.randomUUID(), Role.AUTHORITY), AULA))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void representativeMustBeLinkedToTheStudent() {
    when(relaciones.representanteVinculado(REPRESENTATIVE, STUDENT)).thenReturn(false);

    assertThatThrownBy(
            () ->
                autorizacion.exigirRepresentanteDe(
                    actor(REPRESENTATIVE, Role.REPRESENTATIVE), STUDENT))
        .isInstanceOf(SecurityException.class);
  }

  private static Actor actor(UUID actorId, Role role) {
    return new Actor(actorId, TENANT, Set.of(role));
  }

  private static RegistroAsistencia record(UUID studentId) {
    return new RegistroAsistencia(
        UUID.randomUUID(),
        TENANT,
        UUID.randomUUID(),
        studentId,
        EstadoAsistencia.PRESENTE,
        Instant.parse("2026-12-01T10:00:00Z"));
  }
}
