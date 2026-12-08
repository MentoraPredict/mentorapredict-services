package ec.edu.mentora.idn.application.authorizer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.port.out.authorizer.RecentRevocationsPort;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import ec.edu.mentora.idn.domain.session.UserRevocation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublishAuthorizerStateTest {
  private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final UUID institution = UUID.randomUUID();
  private final List<Object> published = new ArrayList<>();

  @Test
  void publishesTheRevocationsThatCanStillAffectAToken() {
    var revocation = new UserRevocation(UUID.randomUUID(), new SessionRevocation(NOW));
    List<Instant> asked = new ArrayList<>();

    publishing(
            (id, moment) -> {
              asked.add(moment);
              return List.of(revocation);
            })
        .execute(institution);

    assertThat(asked).containsExactly(NOW.minusSeconds(600));
    assertThat(published).containsExactly(institution, List.of(revocation), Duration.ofMinutes(10));
  }

  @Test
  void writesNothingWhenTheRevocationsCannotBeRead() {
    var publication =
        publishing(
            (id, moment) -> {
              throw new IllegalStateException("down");
            });

    assertThatThrownBy(() -> publication.execute(institution))
        .isInstanceOf(IllegalStateException.class);
    assertThat(published).isEmpty();
  }

  private PublishAuthorizerState publishing(RecentRevocationsPort revocations) {
    return new PublishAuthorizerState(
        revocations, (id, recent, kept) -> published.addAll(List.of(id, recent, kept)), CLOCK);
  }
}
