package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.ExternalIdentity;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResolveExternalIdentityTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final ExternalIdentity linked = new ExternalIdentity(UUID.randomUUID(), "subject-1");
  private final ResolveExternalIdentity resolve =
      new ResolveExternalIdentity(
          (id, identity) ->
              Optional.ofNullable(
                  id.equals(institution) ? Map.of(linked, user).get(identity) : null));

  @Test
  void findsTheUserOfALinkedIdentity() {
    assertThat(resolve.execute(institution, linked)).contains(user);
  }

  @Test
  void anIdentityNobodyLinkedHasNoUser() {
    assertThat(resolve.execute(institution, new ExternalIdentity(linked.providerId(), "other")))
        .isEmpty();
    assertThat(resolve.execute(institution, new ExternalIdentity(UUID.randomUUID(), "subject-1")))
        .isEmpty();
    assertThat(resolve.execute(UUID.randomUUID(), linked)).isEmpty();
  }

  @Test
  void aStorageFailureIsNotMistakenForAnUnknownIdentity() {
    ResolveExternalIdentity down =
        new ResolveExternalIdentity(
            (id, identity) -> {
              throw new ServiceUnavailableException("down");
            });

    assertThatThrownBy(() -> down.execute(institution, linked))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
