package ec.edu.mentora.aud.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.domain.breach.AffectedResource;
import ec.edu.mentora.aud.domain.breach.Breach;
import ec.edu.mentora.aud.domain.breach.BreachReport;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The rules of a breach that an institution registers, and the time it has to give notice. */
class BreachTest {
  private final Instant registeredAt = Instant.parse("2026-12-11T15:00:00Z");
  private final Instant from = Instant.parse("2026-12-01T00:00:00Z");
  private final Instant to = Instant.parse("2026-12-10T00:00:00Z");

  @Test
  void theNoticeIsDueADayAfterTheInstitutionLearnedOfIt() {
    Instant knownAt = Instant.parse("2026-12-10T08:30:00Z");

    assertThat(breach("A report was sent to the wrong address", from, to, knownAt).noticeDeadline())
        .isEqualTo(Instant.parse("2026-12-11T08:30:00Z"));
  }

  @Test
  void aBreachNeedsASummaryOfUpToTwoThousandCharacters() {
    for (String summary : List.of("", "   ", "a".repeat(2001))) {
      assertThatThrownBy(() -> breach(summary, from, to, registeredAt))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("summary");
    }
    assertThat(breach("a".repeat(2000), from, to, registeredAt).summary()).hasSize(2000);
  }

  @Test
  void thePeriodStartsBeforeItEnds() {
    for (Instant end : List.of(from, from.minusSeconds(1))) {
      assertThatThrownBy(() -> breach("Lost laptop", from, end, registeredAt))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("period");
    }
  }

  @Test
  void aBreachCannotBeKnownAfterItIsRegistered() {
    Instant afterRegistration = registeredAt.plusSeconds(1);

    assertThatThrownBy(() -> breach("Lost laptop", from, to, afterRegistration))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future");
    assertThat(breach("Lost laptop", from, to, registeredAt).knownAt()).isEqualTo(registeredAt);
  }

  @Test
  void theAffectedResourcesAreFixedWhenTheReportIsMade() {
    AffectedResource student = new AffectedResource("STUDENT", UUID.randomUUID());
    List<AffectedResource> found = new ArrayList<>(List.of(student));

    BreachReport report = new BreachReport(breach("Lost laptop", from, to, registeredAt), found);
    found.clear();

    List<AffectedResource> affected = report.affected();
    assertThat(affected).containsExactly(student);
    assertThatThrownBy(() -> affected.add(student))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  private Breach breach(String summary, Instant start, Instant end, Instant knownAt) {
    return new Breach(
        UUID.randomUUID(),
        UUID.randomUUID(),
        registeredAt,
        UUID.randomUUID(),
        knownAt,
        summary,
        start,
        end,
        null,
        null);
  }
}
