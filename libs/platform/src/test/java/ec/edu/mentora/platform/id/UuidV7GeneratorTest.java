package ec.edu.mentora.platform.id;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7GeneratorTest {

  @Test
  void stampsTheTimeOfItsClockInTheIdentifier() {
    Instant now = Instant.parse("2026-11-27T10:15:30.123Z");

    UUID id = new UuidV7Generator(Clock.fixed(now, ZoneOffset.UTC)).newId();

    assertThat(id.version()).isEqualTo(7);
    assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(now.toEpochMilli());
  }
}
