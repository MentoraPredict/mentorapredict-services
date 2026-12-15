package ec.edu.mentora.peo.infrastructure.academia;

import static ec.edu.mentora.peo.infrastructure.academia.MapeadorAcademiaGrpc.model;
import static ec.edu.mentora.peo.infrastructure.academia.MapeadorAcademiaGrpc.wire;

import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.peo.application.port.out.AcademiaException;
import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Translates the candidate ACA wire contract without implementing academic rules. */
public final class AcademiaGrpcAdapter implements AcademiaPort {
  private final AcademicServiceGrpc.AcademicServiceBlockingStub stub;
  private final long deadlineMillis;

  public AcademiaGrpcAdapter(
      AcademicServiceGrpc.AcademicServiceBlockingStub stub, long deadlineMillis) {
    if (deadlineMillis <= 0) {
      throw new IllegalArgumentException("deadline must be positive");
    }
    this.stub = java.util.Objects.requireNonNull(stub);
    this.deadlineMillis = deadlineMillis;
  }

  private AcademicServiceGrpc.AcademicServiceBlockingStub callStub() {
    return stub.withDeadlineAfter(deadlineMillis, TimeUnit.MILLISECONDS);
  }

  private static <T> T invoke(Supplier<T> action) {
    try {
      return action.get();
    } catch (StatusRuntimeException ex) {
      throw TraductorErroresAcademiaGrpc.from(ex);
    } catch (IllegalArgumentException ex) {
      throw new AcademiaException(AcademiaException.Reason.INTERNAL);
    }
  }

  @Override
  public Period createPeriod(CreatePeriodRequest request) {
    return invoke(() -> model(callStub().createPeriod(wire(request))));
  }

  @Override
  public Period getPeriod(String id) {
    return invoke(
        () ->
            model(
                callStub()
                    .getPeriod(
                        ec.edu.mentora.contracts.academic.v1.IdRequest.newBuilder()
                            .setId(id)
                            .build())));
  }

  @Override
  public ListPeriodsResponse listPeriods(ListPeriodsRequest request) {
    return invoke(() -> model(callStub().listPeriods(wire(request))));
  }

  @Override
  public Period updatePeriod(UpdatePeriodRequest request) {
    return invoke(() -> model(callStub().updatePeriod(wire(request))));
  }

  @Override
  public Period activatePeriod(ActivatePeriodRequest request) {
    return invoke(() -> model(callStub().activatePeriod(wire(request))));
  }

  @Override
  public Period closePeriod(ClosePeriodRequest request) {
    return invoke(() -> model(callStub().closePeriod(wire(request))));
  }

  @Override
  public Period cancelPeriod(CancelPeriodRequest request) {
    return invoke(() -> model(callStub().cancelPeriod(wire(request))));
  }

  @Override
  public EducationLevel createLevel(CreateLevelRequest request) {
    return invoke(() -> model(callStub().createLevel(wire(request))));
  }

  @Override
  public ListLevelsResponse listLevels(ListLevelsRequest request) {
    return invoke(() -> model(callStub().listLevels(wire(request))));
  }

  @Override
  public EducationLevel updateLevel(UpdateLevelRequest request) {
    return invoke(() -> model(callStub().updateLevel(wire(request))));
  }

  @Override
  public Course createCourse(CreateCourseRequest request) {
    return invoke(() -> model(callStub().createCourse(wire(request))));
  }

  @Override
  public Course getCourse(String id) {
    return invoke(
        () ->
            model(
                callStub()
                    .getCourse(
                        ec.edu.mentora.contracts.academic.v1.IdRequest.newBuilder()
                            .setId(id)
                            .build())));
  }

  @Override
  public ListCoursesResponse listCourses(ListCoursesRequest request) {
    return invoke(() -> model(callStub().listCourses(wire(request))));
  }

  @Override
  public Course updateCourse(UpdateCourseRequest request) {
    return invoke(() -> model(callStub().updateCourse(wire(request))));
  }

  @Override
  public Group createGroup(CreateGroupRequest request) {
    return invoke(() -> model(callStub().createGroup(wire(request))));
  }

  @Override
  public Group getGroup(String id) {
    return invoke(
        () ->
            model(
                callStub()
                    .getGroup(
                        ec.edu.mentora.contracts.academic.v1.IdRequest.newBuilder()
                            .setId(id)
                            .build())));
  }

  @Override
  public ListGroupsResponse listGroups(ListGroupsRequest request) {
    return invoke(() -> model(callStub().listGroups(wire(request))));
  }

  @Override
  public Group openGroup(OpenGroupRequest request) {
    return invoke(() -> model(callStub().openGroup(wire(request))));
  }

  @Override
  public Group closeGroup(CloseGroupRequest request) {
    return invoke(() -> model(callStub().closeGroup(wire(request))));
  }

  @Override
  public Group updateCapacity(UpdateCapacityRequest request) {
    return invoke(() -> model(callStub().updateCapacity(wire(request))));
  }

  @Override
  public AcademicStructure getAcademicStructure() {
    return invoke(
        () ->
            model(
                callStub()
                    .getAcademicStructure(
                        ec.edu.mentora.contracts.academic.v1.EmptyRequest.getDefaultInstance())));
  }
}
