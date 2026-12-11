package ec.edu.mentora.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@SuppressWarnings("NullAway")
class AttendanceRecordTest {

  private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID TENANT_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID SESSION_ID = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID STUDENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final Instant RECORDED_AT = Instant.parse("2026-11-30T12:00:00Z");
  private static final Instant DEVICE_RECORDED_AT = Instant.parse("2026-11-30T11:00:00Z");

  private static RegistroAsistencia record(long version, Integer deviceOffsetMinutes) {
    return new RegistroAsistencia(
        ID,
        TENANT_ID,
        SESSION_ID,
        STUDENT_ID,
        EstadoAsistencia.PRESENTE,
        RECORDED_AT,
        version,
        DEVICE_RECORDED_AT,
        deviceOffsetMinutes);
  }

  @Test
  void rejectsRecordsWithoutAttendanceState() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> new RegistroAsistencia(ID, TENANT_ID, SESSION_ID, STUDENT_ID, null, RECORDED_AT));
  }

  @Test
  void rejectsNegativeVersions() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> record(-1, 0))
        .withMessage("The attendance version cannot be negative");
  }

  @Test
  void rejectsDeviceOffsetsOutsideTheSupportedRange() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> record(0, -1081))
        .withMessage("The device offset is out of range");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> record(0, 1081))
        .withMessage("The device offset is out of range");
  }

  @Test
  void acceptsTheInclusiveDeviceOffsetBoundaries() {
    assertThat(record(0, -1080).dispositivoOffsetMinutos()).isEqualTo(-1080);
    assertThat(record(0, 1080).dispositivoOffsetMinutos()).isEqualTo(1080);
  }

  @Test
  void correctionIncrementsTheVersionAndPreservesDeviceMetadata() {
    RegistroAsistencia corrected = record(2, 300).corregido(EstadoAsistencia.ATRASO);

    assertThat(corrected.estado()).isEqualTo(EstadoAsistencia.ATRASO);
    assertThat(corrected.version()).isEqualTo(3);
    assertThat(corrected.dispositivoRegistradoEn()).isEqualTo(DEVICE_RECORDED_AT);
    assertThat(corrected.dispositivoOffsetMinutos()).isEqualTo(300);
  }

  @Test
  void correctionToTheCurrentStateIsIdempotent() {
    RegistroAsistencia current = record(2, null);

    assertThat(current.corregido(EstadoAsistencia.PRESENTE)).isSameAs(current);
  }

  @Test
  void correctionRequiresANewState() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> assertThat(record(0, null).corregido(null)).isNotNull())
        .withMessage("The new state is required");
  }
}
