package ec.edu.mentora.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7Test {

  @Test
  void generatesVersionSevenUuidWithRfcVariantAndTimestampPrefix() {
    long epochMillis = 1_795_000_000_123L;

    UUID id = UuidV7.generar(epochMillis);

    assertThat(id.version()).isEqualTo(7);
    assertThat(id.variant()).isEqualTo(2);
    assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(epochMillis);
  }
}
