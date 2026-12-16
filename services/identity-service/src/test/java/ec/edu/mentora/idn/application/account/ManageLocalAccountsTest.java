package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase.CreateLocalAccountResult.Status;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ManageLocalAccountsTest {

  private static final PersonName NAME = new PersonName("María", "José", "Pérez");
  private static final String ADMIN = "adminmentorapredict";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final PersonLookupPort people = mock(PersonLookupPort.class);
  private final LocalAccountStorePort accounts = mock(LocalAccountStorePort.class);
  private final AdministratorStorePort administrators = mock(AdministratorStorePort.class);
  private final TemporaryPasswordPort passwords = mock(TemporaryPasswordPort.class);
  private final PasswordHashPort hashes = mock(PasswordHashPort.class);
  private final ManageLocalAccounts locals =
      new ManageLocalAccounts(
          people, accounts, administrators, new TemporaryCredentials(passwords, hashes));

  @BeforeEach
  void oneAtATime() {
    when(accounts.forPerson(any(), any(), any()))
        .thenAnswer(
            invocation -> Objects.requireNonNull(invocation.<Supplier<?>>getArgument(2)).get());
    when(administrators.forUsername(any(), any(), any()))
        .thenAnswer(
            invocation -> Objects.requireNonNull(invocation.<Supplier<?>>getArgument(2)).get());
    when(passwords.next()).thenReturn("temp-pass".toCharArray());
    when(hashes.hash(any())).thenReturn("hash");
  }

  @Nested
  class ForAPerson {

    private final UUID person = UUID.randomUUID();

    @BeforeEach
    void aConfirmedPerson() {
      when(people.existsInInstitution(institution, person)).thenReturn(true);
    }

    @Test
    void createsTheAccountWithTheHashAndAnswersThePasswordOnce() {
      when(accounts.usernamesStartingWith(institution, NAME.usernameBase())).thenReturn(Set.of());
      when(accounts.create(institution, person, NAME, "mjperez", "hash"))
          .thenReturn(new LocalAccount(user, "mjperez", true));

      CreateLocalAccountResult result = locals.createForPerson(institution, person, NAME);

      assertThat(result.status()).isEqualTo(Status.CREATED);
      assertThat(result.issued())
          .isEqualTo(new CreateLocalAccountResult.Issued(user, "mjperez", "temp-pass"));
      assertThat(result.toString()).doesNotContain("temp-pass");
    }

    @Test
    void issuesAnotherPasswordWhileTheFirstOneIsTemporary() {
      existing(true);

      assertThat(locals.createForPerson(institution, person, NAME).status())
          .isEqualTo(Status.REISSUED);
      verify(accounts).renewTemporaryPassword(institution, user, "hash");
    }

    @Test
    void neverReplacesAPasswordThePersonChose() {
      existing(false);

      assertThat(locals.createForPerson(institution, person, NAME).status())
          .isEqualTo(Status.CONFLICT);
      verifyNoInteractions(passwords);
    }

    @Test
    void aPersonThePeopleModuleDidNotConfirmGetsNoAccount() {
      when(people.existsInInstitution(institution, person)).thenReturn(false);

      assertThat(locals.createForPerson(institution, person, NAME).status())
          .isEqualTo(Status.PERSON_NOT_CONFIRMED);
      verifyNoInteractions(passwords);
    }

    private void existing(boolean temporary) {
      when(accounts.find(institution, person))
          .thenReturn(Optional.of(new LocalAccount(user, "mjperez", temporary)));
    }
  }

  @Nested
  class ForAnAdministrator {

    @BeforeEach
    void theAccountCanBeRecorded() {
      when(administrators.create(institution, ADMIN, "hash"))
          .thenReturn(new LocalAccount(user, ADMIN, true));
    }

    @Test
    void createsTheAccountWithATemporaryPassword() {
      var result = locals.createAdministrator(institution, ADMIN);

      assertThat(result.status()).isEqualTo(Status.CREATED);
      assertThat(Objects.requireNonNull(result.issued()).temporaryPassword())
          .isEqualTo("temp-pass");
    }

    @Test
    void givesAnotherPasswordOnlyWhileItIsStillTemporary() {
      existing(true, true);

      assertThat(locals.createAdministrator(institution, ADMIN).status())
          .isEqualTo(Status.REISSUED);
      verify(accounts).renewTemporaryPassword(institution, user, "hash");
    }

    @Test
    void neverTouchesTheAccountOfAPersonOrAChosenPassword() {
      existing(true, false);
      assertThat(locals.createAdministrator(institution, ADMIN).status())
          .isEqualTo(Status.CONFLICT);

      existing(false, true);
      assertThat(locals.createAdministrator(institution, ADMIN).status())
          .isEqualTo(Status.CONFLICT);

      verify(accounts, never()).renewTemporaryPassword(any(), any(), any());
    }

    @Test
    void theFirstAdministratorIsCreatedOnlyOnce() {
      assertThat(
              locals.createFirstAdministrator(
                  institution, ADMIN, "chosen at install".toCharArray()))
          .isTrue();

      existing(true, true);
      assertThat(locals.createFirstAdministrator(institution, ADMIN, "another one".toCharArray()))
          .isFalse();

      verify(administrators).create(institution, ADMIN, "hash");
    }

    @Test
    void theAccountOfTheLoadTestsKeepsItsPasswordAndIsCreatedOnlyOnce() {
      assertThat(
              locals.createLoadTestAccount(
                  institution, ADMIN, "chosen for the tests".toCharArray()))
          .isTrue();

      existing(false, true);
      assertThat(locals.createLoadTestAccount(institution, ADMIN, "another one".toCharArray()))
          .isFalse();

      verify(administrators).createWithLastingPassword(institution, ADMIN, "hash");
      verify(administrators, never()).create(any(), any(), any());
    }

    @Test
    void theFirstAdministratorNeedsAUsableNameAndPassword() {
      assertThatThrownBy(
              () ->
                  locals.createFirstAdministrator(
                      institution, "Admin.1", "long enough".toCharArray()))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () -> locals.createFirstAdministrator(institution, ADMIN, "short".toCharArray()))
          .isInstanceOf(IllegalArgumentException.class);
    }

    private void existing(boolean temporary, boolean withoutPerson) {
      when(administrators.find(institution, ADMIN))
          .thenReturn(Optional.of(new LocalAccount(user, ADMIN, temporary)));
      when(administrators.isAdministrative(institution, user)).thenReturn(withoutPerson);
    }
  }
}
