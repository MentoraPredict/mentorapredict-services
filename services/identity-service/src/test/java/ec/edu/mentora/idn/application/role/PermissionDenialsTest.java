package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PermissionDenialsTest {

  private static final String CREATE = "idn.account.create";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final InMemoryUserRoleStore store = new InMemoryUserRoleStore(institution);
  private final UserIdentityStorePort identities = mock(UserIdentityStorePort.class);
  private final PermissionDenials denials = new PermissionDenials(store, identities);

  @Test
  void onlyADenialOfThatPermissionCounts() {
    store.register(user, "ADM");
    store.keepDirect(institution, user, new DirectPermission(Effect.DENY, CREATE, Set.of()), null);

    assertThat(denials.isDenied(institution, user, CREATE)).isTrue();
    assertThat(denials.isDenied(institution, user, "idn.account.read")).isFalse();
  }

  @Test
  void anAccountCarriesTheDenialsOfTheUserItIsLinkedTo() {
    UUID account = UUID.randomUUID();
    store.register(user, "ADM");
    store.keepDirect(institution, user, new DirectPermission(Effect.DENY, CREATE, Set.of()), null);
    when(identities.findUser(
            institution, ReadEffectivePermissions.ownAccount(institution, account)))
        .thenReturn(Optional.of(user));

    assertThat(denials.isDenied(institution, account, CREATE)).isTrue();
  }

  @Test
  void aSubjectThatNamesNoUserHasNoDenials() {
    assertThat(denials.isDenied(institution, UUID.randomUUID(), CREATE)).isFalse();
  }
}
