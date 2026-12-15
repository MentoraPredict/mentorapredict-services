package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.CancelPeriodRequest;
import ec.edu.mentora.contracts.academic.v1.CloseGroupRequest;
import ec.edu.mentora.contracts.academic.v1.ClosePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.Course;
import ec.edu.mentora.contracts.academic.v1.CourseState;
import ec.edu.mentora.contracts.academic.v1.CreateCourseRequest;
import ec.edu.mentora.contracts.academic.v1.CreateGroupRequest;
import ec.edu.mentora.contracts.academic.v1.CreateLevelRequest;
import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.EducationLevel;
import ec.edu.mentora.contracts.academic.v1.EmptyRequest;
import ec.edu.mentora.contracts.academic.v1.Group;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.LevelState;
import ec.edu.mentora.contracts.academic.v1.ListCoursesRequest;
import ec.edu.mentora.contracts.academic.v1.ListGroupsRequest;
import ec.edu.mentora.contracts.academic.v1.ListLevelsRequest;
import ec.edu.mentora.contracts.academic.v1.ListPeriodsRequest;
import ec.edu.mentora.contracts.academic.v1.OpenGroupRequest;
import ec.edu.mentora.contracts.academic.v1.Period;
import ec.edu.mentora.contracts.academic.v1.UpdateCapacityRequest;
import ec.edu.mentora.contracts.academic.v1.UpdateCourseRequest;
import ec.edu.mentora.contracts.academic.v1.UpdateLevelRequest;
import ec.edu.mentora.contracts.academic.v1.UpdatePeriodRequest;
import io.grpc.Status;
import org.junit.jupiter.api.Test;

class RpcAcademicosPostgresIT extends BaseGrpcPostgresIT {
  @Test
  void cicloCompletoDeLosVeintiunRpc() {
    var cliente = clienteA();
    Period periodo = crearPeriodo(cliente, "PER1");
    periodo = actualizarPeriodo(cliente, periodo);
    EducationLevel nivel = gestionarNivel(cliente);
    Course curso = gestionarCurso(cliente, nivel);
    Group grupo = gestionarGrupo(cliente, periodo, curso);
    assertThat(cliente.getAcademicStructure(EmptyRequest.getDefaultInstance()).getGroupsList())
        .extracting(Group::getId)
        .contains(grupo.getId());
    cliente.closePeriod(
        ClosePeriodRequest.newBuilder()
            .setId(periodo.getId())
            .setExpectedVersion(periodo.getVersion())
            .build());
    comprobarTransicionesRestantes(cliente, curso);
  }

  private static void comprobarTransicionesRestantes(
      AcademicServiceGrpc.AcademicServiceBlockingStub cliente, Course curso) {
    Period cancelable = crearPeriodo(cliente, "PER2");
    assertThat(
            cliente
                .cancelPeriod(
                    CancelPeriodRequest.newBuilder()
                        .setId(cancelable.getId())
                        .setExpectedVersion(0)
                        .build())
                .getVersion())
        .isEqualTo(1);
    Period activo = crearPeriodo(cliente, "PER3");
    activo =
        cliente.activatePeriod(
            ActivatePeriodRequest.newBuilder().setId(activo.getId()).setExpectedVersion(0).build());
    Group abierto = crearGrupo(cliente, activo, curso, "B");
    abierto =
        cliente.openGroup(
            OpenGroupRequest.newBuilder().setId(abierto.getId()).setExpectedVersion(0).build());
    Group finalAbierto = abierto;
    assertThatThrownBy(
            () ->
                cliente.closeGroup(
                    CloseGroupRequest.newBuilder()
                        .setId(finalAbierto.getId())
                        .setExpectedVersion(finalAbierto.getVersion())
                        .build()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.FAILED_PRECONDITION));
  }

  private static Period crearPeriodo(
      AcademicServiceGrpc.AcademicServiceBlockingStub c, String codigo) {
    return c.createPeriod(
        CreatePeriodRequest.newBuilder()
            .setCode(codigo)
            .setName("Periodo")
            .setStartDate("2027-01-01")
            .setEndDate("2027-12-31")
            .build());
  }

  private static Period actualizarPeriodo(
      AcademicServiceGrpc.AcademicServiceBlockingStub c, Period p) {
    assertThat(c.getPeriod(IdRequest.newBuilder().setId(p.getId()).build()).getId())
        .isEqualTo(p.getId());
    assertThat(c.listPeriods(ListPeriodsRequest.getDefaultInstance()).getPeriodsCount())
        .isGreaterThan(0);
    var request =
        UpdatePeriodRequest.newBuilder()
            .setId(p.getId())
            .setCode(p.getCode())
            .setName("Editado")
            .setStartDate(p.getStartDate())
            .setEndDate(p.getEndDate())
            .setExpectedVersion(0)
            .build();
    p = c.updatePeriod(request);
    assertThatThrownBy(() -> c.updatePeriod(request))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode()).isEqualTo(Status.Code.ABORTED));
    return c.activatePeriod(
        ActivatePeriodRequest.newBuilder()
            .setId(p.getId())
            .setExpectedVersion(p.getVersion())
            .build());
  }

  private static EducationLevel gestionarNivel(AcademicServiceGrpc.AcademicServiceBlockingStub c) {
    var nivel =
        c.createLevel(
            CreateLevelRequest.newBuilder().setCode("NIV").setName("Nivel").setOrder(1).build());
    assertThat(c.listLevels(ListLevelsRequest.getDefaultInstance()).getLevelsCount())
        .isGreaterThan(0);
    return c.updateLevel(
        UpdateLevelRequest.newBuilder()
            .setId(nivel.getId())
            .setCode("NIV")
            .setName("Nivel actualizado")
            .setOrder(1)
            .setState(LevelState.LEVEL_STATE_ACTIVE)
            .build());
  }

  private static Course gestionarCurso(
      AcademicServiceGrpc.AcademicServiceBlockingStub c, EducationLevel n) {
    var curso =
        c.createCourse(
            CreateCourseRequest.newBuilder()
                .setLevelId(n.getId())
                .setCode("CUR")
                .setName("Curso")
                .setOrder(1)
                .build());
    assertThat(c.getCourse(IdRequest.newBuilder().setId(curso.getId()).build()).getId())
        .isEqualTo(curso.getId());
    assertThat(
            c.listCourses(ListCoursesRequest.newBuilder().setLevelId(n.getId()).build())
                .getCoursesCount())
        .isEqualTo(1);
    return c.updateCourse(
        UpdateCourseRequest.newBuilder()
            .setId(curso.getId())
            .setLevelId(n.getId())
            .setCode("CUR")
            .setName("Curso actualizado")
            .setOrder(1)
            .setState(CourseState.COURSE_STATE_ACTIVE)
            .build());
  }

  private static Group crearGrupo(
      AcademicServiceGrpc.AcademicServiceBlockingStub c, Period p, Course curso, String codigo) {
    return c.createGroup(
        CreateGroupRequest.newBuilder()
            .setPeriodId(p.getId())
            .setCourseId(curso.getId())
            .setCode(codigo)
            .setCapacity(10)
            .build());
  }

  private static Group gestionarGrupo(
      AcademicServiceGrpc.AcademicServiceBlockingStub c, Period p, Course curso) {
    var grupo = crearGrupo(c, p, curso, "A");
    assertThat(c.getGroup(IdRequest.newBuilder().setId(grupo.getId()).build()).getId())
        .isEqualTo(grupo.getId());
    assertThat(
            c.listGroups(ListGroupsRequest.newBuilder().setPeriodId(p.getId()).build())
                .getGroupsCount())
        .isEqualTo(1);
    grupo =
        c.updateCapacity(
            UpdateCapacityRequest.newBuilder()
                .setGroupId(grupo.getId())
                .setCapacity(12)
                .setExpectedVersion(0)
                .build());
    return c.closeGroup(
        CloseGroupRequest.newBuilder()
            .setId(grupo.getId())
            .setExpectedVersion(grupo.getVersion())
            .build());
  }
}
