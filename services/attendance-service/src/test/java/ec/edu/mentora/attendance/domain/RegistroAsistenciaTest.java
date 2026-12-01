package ec.edu.mentora.attendance.domain;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RegistroAsistenciaTest {

  @Test
  @SuppressWarnings("NullAway")
  void rejectsRecordsWithoutAttendanceState() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new RegistroAsistencia(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    null,
                    Instant.parse("2026-11-30T12:00:00Z")));
  }
}
