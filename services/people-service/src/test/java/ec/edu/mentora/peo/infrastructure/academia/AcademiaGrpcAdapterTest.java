package ec.edu.mentora.peo.infrastructure.academia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.ListCoursesRequest;
import ec.edu.mentora.contracts.academic.v1.ListCoursesResponse;
import ec.edu.mentora.contracts.academic.v1.Period;
import ec.edu.mentora.peo.application.port.out.AcademiaException;
import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class AcademiaGrpcAdapterTest {
  @Test
  void preservesOptionalZeroVersionAndDeadline() throws Exception {
    var received = new AtomicReference<ActivatePeriodRequest>();
    var deadline = new AtomicReference<Boolean>();
    var service =
        new AcademicServiceGrpc.AcademicServiceImplBase() {
          @Override
          public void activatePeriod(
              ActivatePeriodRequest request, StreamObserver<Period> response) {
            received.set(request);
            deadline.set(Context.current().getDeadline() != null);
            response.onNext(Period.newBuilder().setVersion(7).build());
            response.onCompleted();
          }
        };
    String name = InProcessServerBuilder.generateName();
    Server server =
        InProcessServerBuilder.forName(name).directExecutor().addService(service).build().start();
    ManagedChannel channel = InProcessChannelBuilder.forName(name).directExecutor().build();
    try {
      var client = new AcademiaGrpcAdapter(AcademicServiceGrpc.newBlockingStub(channel), 1000);
      var result =
          client.activatePeriod(new AcademiaPort.ActivatePeriodRequest("id", Optional.of(0L)));
      assertThat(received.get().hasExpectedVersion()).isTrue();
      assertThat(received.get().getExpectedVersion()).isZero();
      assertThat(deadline.get()).isTrue();
      assertThat(result.version()).isEqualTo(7);
    } finally {
      channel.shutdownNow();
      server.shutdownNow();
    }
  }

  @Test
  void preservesPagingAndOptionalFilter() throws Exception {
    var received = new AtomicReference<ListCoursesRequest>();
    var service =
        new AcademicServiceGrpc.AcademicServiceImplBase() {
          @Override
          public void listCourses(
              ListCoursesRequest request, StreamObserver<ListCoursesResponse> response) {
            received.set(request);
            response.onNext(ListCoursesResponse.newBuilder().setNextPageToken("next").build());
            response.onCompleted();
          }
        };
    String name = InProcessServerBuilder.generateName();
    Server server =
        InProcessServerBuilder.forName(name).directExecutor().addService(service).build().start();
    ManagedChannel channel = InProcessChannelBuilder.forName(name).directExecutor().build();
    try {
      var client = new AcademiaGrpcAdapter(AcademicServiceGrpc.newBlockingStub(channel), 1000);
      var result =
          client.listCourses(new AcademiaPort.ListCoursesRequest(Optional.empty(), 25, "previous"));
      assertThat(received.get().hasLevelId()).isFalse();
      assertThat(received.get().getPageSize()).isEqualTo(25);
      assertThat(received.get().getPageToken()).isEqualTo("previous");
      assertThat(result.nextPageToken()).isEqualTo("next");
    } finally {
      channel.shutdownNow();
      server.shutdownNow();
    }
  }

  @Test
  void responseListsAreDefensiveAndUnmodifiable() {
    var source = new java.util.ArrayList<AcademiaPort.Course>();
    var page = new AcademiaPort.ListCoursesResponse(source, "");
    source.add(
        new AcademiaPort.Course(
            "id", "level", "code", "name", 1, AcademiaPort.CourseState.COURSE_STATE_ACTIVE));
    assertThat(page.courses()).isEmpty();
    assertThatThrownBy(() -> page.courses().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void hidesRemoteDetailsAndMapsFailure() {
    var failure =
        TraductorErroresAcademiaGrpc.from(
            Status.PERMISSION_DENIED.withDescription("private").asRuntimeException());
    assertThat(failure.reason()).isEqualTo(AcademiaException.Reason.FORBIDDEN);
    assertThat(failure.getMessage()).doesNotContain("private");
    assertThatThrownBy(() -> new AcademiaGrpcAdapter(null, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
