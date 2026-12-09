package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult.Status;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalAccount;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateAdministratorTest {
  private static final String NAME = "adminmentorapredict";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final AdministratorStorePort store = mock(AdministratorStorePort.class);
  private final LocalAccountStorePort accounts = mock(LocalAccountStorePort.class);
  private final TemporaryPasswordPort passwords = mock(TemporaryPasswordPort.class);
  private final PasswordHashPort hashes = mock(PasswordHashPort.class);
  private final CreateAdministrator create =
      new CreateAdministrator(store, accounts, new TemporaryCredentials(passwords, hashes));
  private final CreateFirstAdministrator first = new CreateFirstAdministrator(store, hashes);

  @BeforeEach
  void oneAtATime() {
    when(store.forUsername(any(), any(), any()))
        .thenAnswer(
            invocation -> Objects.requireNonNull(invocation.<Supplier<?>>getArgument(2)).get());
    when(passwords.next()).thenReturn("temp-pass".toCharArray());
    when(hashes.hash(any())).thenReturn("hash");
    when(store.create(institution, NAME, "hash")).thenReturn(new LocalAccount(user, NAME, true));
  }

  @Test
  void createsTheAccountWithATemporaryPassword() {
    var result = create.execute(institution, NAME);

    assertThat(result.status()).isEqualTo(Status.CREATED);
    assertThat(Objects.requireNonNull(result.issued()).temporaryPassword()).isEqualTo("temp-pass");
  }

  @Test
  void givesAnotherPasswordOnlyWhileItIsStillTemporary() {
    existing(true, true);

    assertThat(create.execute(institution, NAME).status()).isEqualTo(Status.REISSUED);
    verify(accounts).renewTemporaryPassword(institution, user, "hash");
  }

  @Test
  void neverTouchesTheAccountOfAPersonOrAChosenPassword() {
    existing(true, false);
    assertThat(create.execute(institution, NAME).status()).isEqualTo(Status.CONFLICT);

    existing(false, true);
    assertThat(create.execute(institution, NAME).status()).isEqualTo(Status.CONFLICT);

    verify(accounts, never()).renewTemporaryPassword(any(), any(), any());
  }

  @Test
  void theFirstAdministratorIsCreatedOnlyOnce() {
    assertThat(first.execute(institution, NAME, "chosen at install".toCharArray())).isTrue();

    existing(true, true);
    assertThat(first.execute(institution, NAME, "another one".toCharArray())).isFalse();
    verify(store).create(institution, NAME, "hash");
  }

  @Test
  void theFirstAdministratorNeedsAUsableNameAndPassword() {
    assertThatThrownBy(() -> first.execute(institution, "Admin.1", "long enough".toCharArray()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> first.execute(institution, NAME, "short".toCharArray()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private void existing(boolean temporary, boolean withoutPerson) {
    when(store.find(institution, NAME))
        .thenReturn(Optional.of(new LocalAccount(user, NAME, temporary)));
    when(store.isAdministrative(institution, user)).thenReturn(withoutPerson);
  }
}
