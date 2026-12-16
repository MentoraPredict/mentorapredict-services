package ec.edu.mentora.aud.domain;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What a checkpoint signs and what the next one links to. */
class IntegrityCheckpointTest {
  private final UUID tenant = UUID.randomUUID();
  private final Instant signedAt = Instant.parse("2026-12-11T15:00:00.123456Z");

  @Test
  void theSignedTextNamesTheInstitutionAndEveryField() {
    String content = checkpoint("sig").signedContent(tenant);

    assertThat(content)
        .isEqualTo(
            "mentora-audit-checkpoint-v1|"
                + tenant
                + "|3|11|20|"
                + "a".repeat(64)
                + "|"
                + "b".repeat(64)
                + "|2026-12-11T15:00:00.123456Z");
  }

  @Test
  void anotherInstitutionSignsAnotherText() {
    assertThat(checkpoint("sig").signedContent(UUID.randomUUID()))
        .isNotEqualTo(checkpoint("sig").signedContent(tenant));
  }

  @Test
  void theHashCoversTheSignatureSoTheNextCheckpointVouchesForIt() {
    assertThat(checkpoint("one").hash(tenant))
        .hasSize(64)
        .isNotEqualTo(checkpoint("two").hash(tenant))
        .isEqualTo(checkpoint("one").hash(tenant));
  }

  private IntegrityCheckpoint checkpoint(String signature) {
    return new IntegrityCheckpoint(
        UUID.randomUUID(), 3, 11, 20, "a".repeat(64), "b".repeat(64), signedAt, "key", signature);
  }
}
