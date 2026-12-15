package ec.edu.mentora.peo.infrastructure.academia;

import ec.edu.mentora.peo.application.port.out.AcademiaPort.AcademicStructure;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ActivatePeriodRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CancelPeriodRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.Capacity;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CloseGroupRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ClosePeriodRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.Course;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CourseState;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CreateCourseRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CreateGroupRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CreateLevelRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.CreatePeriodRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.EducationLevel;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.Group;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.GroupState;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.LevelState;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListCoursesRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListCoursesResponse;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListGroupsRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListGroupsResponse;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListLevelsRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListLevelsResponse;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListPeriodsRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.ListPeriodsResponse;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.OpenGroupRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.Period;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.PeriodState;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.UpdateCapacityRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.UpdateCourseRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.UpdateLevelRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaPort.UpdatePeriodRequest;

/** Maps between the application port and the candidate ACA protocol. */
final class MapeadorAcademiaGrpc {
  private MapeadorAcademiaGrpc() {}

  static ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest wire(
      ActivatePeriodRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest.newBuilder();
    builder.setId(value.id());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.CancelPeriodRequest wire(CancelPeriodRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.CancelPeriodRequest.newBuilder();
    builder.setId(value.id());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.CloseGroupRequest wire(CloseGroupRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.CloseGroupRequest.newBuilder();
    builder.setId(value.id());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.ClosePeriodRequest wire(ClosePeriodRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.ClosePeriodRequest.newBuilder();
    builder.setId(value.id());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.CreateCourseRequest wire(CreateCourseRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.CreateCourseRequest.newBuilder();
    builder.setLevelId(value.levelId());
    builder.setCode(value.code());
    builder.setName(value.name());
    builder.setOrder(value.order());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.CreateGroupRequest wire(CreateGroupRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.CreateGroupRequest.newBuilder();
    builder.setPeriodId(value.periodId());
    builder.setCourseId(value.courseId());
    builder.setCode(value.code());
    builder.setCapacity(value.capacity());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.CreateLevelRequest wire(CreateLevelRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.CreateLevelRequest.newBuilder();
    builder.setCode(value.code());
    builder.setName(value.name());
    builder.setOrder(value.order());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest wire(CreatePeriodRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest.newBuilder();
    builder.setCode(value.code());
    builder.setName(value.name());
    builder.setStartDate(value.startDate());
    builder.setEndDate(value.endDate());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.ListCoursesRequest wire(ListCoursesRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.ListCoursesRequest.newBuilder();
    value.levelId().ifPresent(builder::setLevelId);
    builder.setPageSize(value.pageSize());
    builder.setPageToken(value.pageToken());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.ListGroupsRequest wire(ListGroupsRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.ListGroupsRequest.newBuilder();
    value.periodId().ifPresent(builder::setPeriodId);
    builder.setPageSize(value.pageSize());
    builder.setPageToken(value.pageToken());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.ListLevelsRequest wire(ListLevelsRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.ListLevelsRequest.newBuilder();
    builder.setPageSize(value.pageSize());
    builder.setPageToken(value.pageToken());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.ListPeriodsRequest wire(ListPeriodsRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.ListPeriodsRequest.newBuilder();
    builder.setPageSize(value.pageSize());
    builder.setPageToken(value.pageToken());
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.OpenGroupRequest wire(OpenGroupRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.OpenGroupRequest.newBuilder();
    builder.setId(value.id());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.UpdateCapacityRequest wire(
      UpdateCapacityRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.UpdateCapacityRequest.newBuilder();
    builder.setGroupId(value.groupId());
    builder.setCapacity(value.capacity());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.UpdateCourseRequest wire(UpdateCourseRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.UpdateCourseRequest.newBuilder();
    builder.setId(value.id());
    builder.setLevelId(value.levelId());
    builder.setCode(value.code());
    builder.setName(value.name());
    builder.setOrder(value.order());
    builder.setState(
        ec.edu.mentora.contracts.academic.v1.CourseState.valueOf(value.state().name()));
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.UpdateLevelRequest wire(UpdateLevelRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.UpdateLevelRequest.newBuilder();
    builder.setId(value.id());
    builder.setCode(value.code());
    builder.setName(value.name());
    builder.setOrder(value.order());
    builder.setState(ec.edu.mentora.contracts.academic.v1.LevelState.valueOf(value.state().name()));
    return builder.build();
  }

  static ec.edu.mentora.contracts.academic.v1.UpdatePeriodRequest wire(UpdatePeriodRequest value) {
    var builder = ec.edu.mentora.contracts.academic.v1.UpdatePeriodRequest.newBuilder();
    builder.setId(value.id());
    builder.setCode(value.code());
    builder.setName(value.name());
    builder.setStartDate(value.startDate());
    builder.setEndDate(value.endDate());
    value.expectedVersion().ifPresent(builder::setExpectedVersion);
    return builder.build();
  }

  static AcademicStructure model(ec.edu.mentora.contracts.academic.v1.AcademicStructure value) {
    return new AcademicStructure(
        value.getPeriodsList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getLevelsList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getCoursesList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getGroupsList().stream().map(MapeadorAcademiaGrpc::model).toList());
  }

  static Capacity model(ec.edu.mentora.contracts.academic.v1.Capacity value) {
    return new Capacity(value.getTotal(), value.getOccupied());
  }

  static Course model(ec.edu.mentora.contracts.academic.v1.Course value) {
    return new Course(
        value.getId(),
        value.getLevelId(),
        value.getCode(),
        value.getName(),
        value.getOrder(),
        CourseState.valueOf(value.getState().name()));
  }

  static EducationLevel model(ec.edu.mentora.contracts.academic.v1.EducationLevel value) {
    return new EducationLevel(
        value.getId(),
        value.getCode(),
        value.getName(),
        value.getOrder(),
        LevelState.valueOf(value.getState().name()));
  }

  static Group model(ec.edu.mentora.contracts.academic.v1.Group value) {
    return new Group(
        value.getId(),
        value.getPeriodId(),
        value.getCourseId(),
        value.getCode(),
        model(value.getCapacity()),
        GroupState.valueOf(value.getState().name()),
        value.getVersion());
  }

  static ListCoursesResponse model(ec.edu.mentora.contracts.academic.v1.ListCoursesResponse value) {
    return new ListCoursesResponse(
        value.getCoursesList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getNextPageToken());
  }

  static ListGroupsResponse model(ec.edu.mentora.contracts.academic.v1.ListGroupsResponse value) {
    return new ListGroupsResponse(
        value.getGroupsList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getNextPageToken());
  }

  static ListLevelsResponse model(ec.edu.mentora.contracts.academic.v1.ListLevelsResponse value) {
    return new ListLevelsResponse(
        value.getLevelsList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getNextPageToken());
  }

  static ListPeriodsResponse model(ec.edu.mentora.contracts.academic.v1.ListPeriodsResponse value) {
    return new ListPeriodsResponse(
        value.getPeriodsList().stream().map(MapeadorAcademiaGrpc::model).toList(),
        value.getNextPageToken());
  }

  static Period model(ec.edu.mentora.contracts.academic.v1.Period value) {
    return new Period(
        value.getId(),
        value.getCode(),
        value.getName(),
        value.getStartDate(),
        value.getEndDate(),
        PeriodState.valueOf(value.getState().name()),
        value.getVersion());
  }
}
