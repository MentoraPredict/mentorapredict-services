package ec.edu.mentora.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.protobuf.DynamicMessage;
import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.contracts.academic.v1.AcademicServiceProto;
import ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.Group;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.Period;
import ec.edu.mentora.contracts.academic.v1.UpdateCapacityRequest;
import ec.edu.mentora.contracts.academic.v1.UpdatePeriodRequest;
import ec.edu.mentora.contracts.attendance.v1.AttendanceServiceGrpc;
import org.junit.jupiter.api.Test;

class AcademicContractTest {
  @Test
  void periodVersionPresenceDistinguishesMissingAndZeroAfterSerialization() throws Exception {
    var missing =
        UpdatePeriodRequest.parseFrom(UpdatePeriodRequest.newBuilder().build().toByteArray());
    var zero =
        UpdatePeriodRequest.parseFrom(
            UpdatePeriodRequest.newBuilder().setExpectedVersion(0).build().toByteArray());
    assertThat(missing.hasExpectedVersion()).isFalse();
    assertThat(zero.hasExpectedVersion()).isTrue();
    assertThat(zero.getExpectedVersion()).isZero();
  }

  @Test
  void activationVersionPresenceDistinguishesMissingAndZeroAfterSerialization() throws Exception {
    var missing =
        ActivatePeriodRequest.parseFrom(ActivatePeriodRequest.newBuilder().build().toByteArray());
    var zero =
        ActivatePeriodRequest.parseFrom(
            ActivatePeriodRequest.newBuilder().setExpectedVersion(0).build().toByteArray());
    assertThat(missing.hasExpectedVersion()).isFalse();
    assertThat(zero.hasExpectedVersion()).isTrue();
    assertThat(zero.getExpectedVersion()).isZero();
  }

  @Test
  void legacyActivationWireShapeDoesNotSupplyExpectedVersion() throws Exception {
    byte[] legacy = IdRequest.newBuilder().setId("period-id").build().toByteArray();
    ActivatePeriodRequest parsed = ActivatePeriodRequest.parseFrom(legacy);
    assertThat(parsed.getId()).isEqualTo("period-id");
    assertThat(parsed.hasExpectedVersion()).isFalse();
  }

  @Test
  void capacityVersionPresenceDistinguishesMissingAndZeroAfterSerialization() throws Exception {
    var missing =
        UpdateCapacityRequest.parseFrom(UpdateCapacityRequest.newBuilder().build().toByteArray());
    var zero =
        UpdateCapacityRequest.parseFrom(
            UpdateCapacityRequest.newBuilder().setExpectedVersion(0).build().toByteArray());
    assertThat(missing.hasExpectedVersion()).isFalse();
    assertThat(zero.hasExpectedVersion()).isTrue();
    assertThat(zero.getExpectedVersion()).isZero();
  }

  @Test
  void longVersionsSurviveBinaryRoundTrips() throws Exception {
    long version = (long) Integer.MAX_VALUE + 19;
    assertThat(
            Period.parseFrom(Period.newBuilder().setVersion(version).build().toByteArray())
                .getVersion())
        .isEqualTo(version);
    assertThat(
            Group.parseFrom(Group.newBuilder().setVersion(version).build().toByteArray())
                .getVersion())
        .isEqualTo(version);
    assertThat(
            UpdatePeriodRequest.parseFrom(
                    UpdatePeriodRequest.newBuilder()
                        .setExpectedVersion(version)
                        .build()
                        .toByteArray())
                .getExpectedVersion())
        .isEqualTo(version);
    assertThat(
            ActivatePeriodRequest.parseFrom(
                    ActivatePeriodRequest.newBuilder()
                        .setExpectedVersion(version)
                        .build()
                        .toByteArray())
                .getExpectedVersion())
        .isEqualTo(version);
    assertThat(
            UpdateCapacityRequest.parseFrom(
                    UpdateCapacityRequest.newBuilder()
                        .setExpectedVersion(version)
                        .build()
                        .toByteArray())
                .getExpectedVersion())
        .isEqualTo(version);
  }

  @Test
  void acaAndAttendanceStubsHaveSeparateDescriptors() {
    assertThat(AcademicServiceGrpc.getServiceDescriptor().getName())
        .isEqualTo("mentora.academic.v1.AcademicService");
    assertThat(AcademicServiceGrpc.getServiceDescriptor().getMethods()).hasSize(21);
    assertThat(AttendanceServiceGrpc.getServiceDescriptor().getName())
        .isEqualTo("mentora.attendance.v1.AttendanceService");
    assertThat(AttendanceServiceGrpc.getServiceDescriptor().getMethods()).isNotEmpty();
  }

  @Test
  void lifecycleRequestsPreserveVersionPresenceAndLongValues() throws Exception {
    var file = AcademicServiceProto.getDescriptor();
    for (String name :
        new String[] {
          "ClosePeriodRequest", "CancelPeriodRequest", "OpenGroupRequest", "CloseGroupRequest"
        }) {
      var descriptor = file.findMessageTypeByName(name);
      var field = descriptor.findFieldByName("expected_version");
      var missing = DynamicMessage.getDefaultInstance(descriptor);
      assertThat(missing.hasField(field)).isFalse();
      var zero = DynamicMessage.newBuilder(descriptor).setField(field, 0L).build();
      assertThat(DynamicMessage.parseFrom(descriptor, zero.toByteArray()).hasField(field)).isTrue();
      long large = (long) Integer.MAX_VALUE + 1;
      var message = DynamicMessage.newBuilder(descriptor).setField(field, large).build();
      assertThat(DynamicMessage.parseFrom(descriptor, message.toByteArray()).getField(field))
          .isEqualTo(large);
    }
  }

  @Test
  void paginationFieldsRetainFilterNumbersAndRoundTrip() throws Exception {
    var file = AcademicServiceProto.getDescriptor();
    for (String name :
        new String[] {
          "ListPeriodsRequest", "ListLevelsRequest", "ListCoursesRequest", "ListGroupsRequest"
        }) {
      var descriptor = file.findMessageTypeByName(name);
      var size = descriptor.findFieldByName("page_size");
      var token = descriptor.findFieldByName("page_token");
      var message =
          DynamicMessage.newBuilder(descriptor).setField(size, 200).setField(token, "t").build();
      var parsed = DynamicMessage.parseFrom(descriptor, message.toByteArray());
      assertThat(parsed.getField(size)).isEqualTo(200);
      assertThat(parsed.getField(token)).isEqualTo("t");
    }
    assertThat(
            file.findMessageTypeByName("ListCoursesRequest")
                .findFieldByName("level_id")
                .getNumber())
        .isEqualTo(1);
    assertThat(
            file.findMessageTypeByName("ListGroupsRequest")
                .findFieldByName("period_id")
                .getNumber())
        .isEqualTo(1);
    for (String name :
        new String[] {
          "ListPeriodsResponse", "ListLevelsResponse", "ListCoursesResponse", "ListGroupsResponse"
        }) {
      assertThat(file.findMessageTypeByName(name).findFieldByName("next_page_token").getNumber())
          .isEqualTo(2);
    }
  }
}
