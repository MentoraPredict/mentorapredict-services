package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.domain.account.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResolveExternalIdentityTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final ExternalIdentity linked = new ExternalIdentity(UUID.randomUUID(), "subject-1");
  private final UserIdentityStorePort store = mock(UserIdentityStorePort.class);
  private final ResolveExternalIdentity resolve = new ResolveExternalIdentity(store);

  @BeforeEach
  void link() {
    when(store.findUser(institution, linked)).thenReturn(Optional.of(user));
  }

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
    when(store.findUser(institution, linked)).thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> resolve.execute(institution, linked))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
