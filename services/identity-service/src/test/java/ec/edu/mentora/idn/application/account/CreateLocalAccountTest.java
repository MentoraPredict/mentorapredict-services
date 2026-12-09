package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult.Status;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalAccount;
import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateLocalAccountTest {
  private static final PersonName NAME = new PersonName("María", "José", "Pérez");

  private final UUID institution = UUID.randomUUID();
  private final UUID person = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final PersonLookupPort people = mock(PersonLookupPort.class);
  private final LocalAccountStorePort accounts = mock(LocalAccountStorePort.class);
  private final TemporaryPasswordPort passwords = mock(TemporaryPasswordPort.class);
  private final PasswordHashPort hashes = mock(PasswordHashPort.class);
  private final CreateLocalAccount create =
      new CreateLocalAccount(people, accounts, new TemporaryCredentials(passwords, hashes));

  @BeforeEach
  void aConfirmedPerson() {
    when(accounts.forPerson(any(), any(), any()))
        .thenAnswer(
            invocation -> Objects.requireNonNull(invocation.<Supplier<?>>getArgument(2)).get());
    when(people.existsInInstitution(institution, person)).thenReturn(true);
    when(passwords.next()).thenReturn("temp-pass".toCharArray());
    when(hashes.hash(any())).thenReturn("hash");
  }

  @Test
  void createsTheAccountWithTheHashAndAnswersThePasswordOnce() {
    when(accounts.usernamesStartingWith(institution, NAME.usernameBase())).thenReturn(Set.of());
    when(accounts.create(institution, person, "mjperez", "hash"))
        .thenReturn(new LocalAccount(user, "mjperez", true));

    CreateLocalAccountResult result = execute();

    assertThat(result.status()).isEqualTo(Status.CREATED);
    assertThat(result.issued())
        .isEqualTo(new CreateLocalAccountResult.Issued(user, "mjperez", "temp-pass"));
    assertThat(result.toString()).doesNotContain("temp-pass");
  }

  @Test
  void issuesAnotherPasswordWhileTheFirstOneIsTemporary() {
    existing(true);

    assertThat(execute().status()).isEqualTo(Status.REISSUED);
    verify(accounts).renewTemporaryPassword(institution, user, "hash");
  }

  @Test
  void neverReplacesAPasswordThePersonChose() {
    existing(false);

    assertThat(execute().status()).isEqualTo(Status.CONFLICT);
    verifyNoInteractions(passwords);
  }

  @Test
  void aPersonThePeopleModuleDidNotConfirmGetsNoAccount() {
    when(people.existsInInstitution(institution, person)).thenReturn(false);

    assertThat(execute().status()).isEqualTo(Status.PERSON_NOT_CONFIRMED);
    verifyNoInteractions(passwords);
  }

  private void existing(boolean temporary) {
    when(accounts.find(institution, person))
        .thenReturn(Optional.of(new LocalAccount(user, "mjperez", temporary)));
  }

  private CreateLocalAccountResult execute() {
    return create.execute(institution, person, NAME);
  }
}
