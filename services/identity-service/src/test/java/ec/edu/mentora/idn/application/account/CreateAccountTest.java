package ec.edu.mentora.idn.application.account;

import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.ALREADY_CREATED;
import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.CONFLICT;
import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.PERSON_NOT_CONFIRMED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.account.AccountCreationStorePort;
import ec.edu.mentora.idn.application.port.out.account.AccountProvisioningPort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.domain.account.AccountLink;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateAccountTest {
  private static final String EMAIL = "person@example.test";
  private final UUID tenant = UUID.randomUUID();
  private final UUID person = UUID.randomUUID();
  private final UUID account = UUID.randomUUID();
  private final AccountLink link = new AccountLink(tenant, person, account);
  private final PersonLookupPort people = mock(PersonLookupPort.class);
  private final AccountProvisioningPort accounts = mock(AccountProvisioningPort.class);
  private final AccountCreationStorePort store = mock(AccountCreationStorePort.class);
  private final CreateAccount useCase = new CreateAccount(people, accounts, store);

  @BeforeEach
  void runStoreCallbacks() {
    when(store.forPerson(eq(tenant), eq(person), any()))
        .thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
  }

  @Test
  void aUserWhoOnlyHasALocalAccountGetsNothingInKeycloak() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(store.isUser(tenant, person)).thenReturn(true);

    assertThat(useCase.execute(tenant, person, EMAIL).status()).isEqualTo(CONFLICT);

    verifyNoInteractions(accounts);
  }

  @Test
  void unknownPersonPreventsProvisioning() {
    assertThat(useCase.execute(tenant, person, EMAIL).status()).isEqualTo(PERSON_NOT_CONFIRMED);

    verifyNoInteractions(accounts);
  }

  @Test
  void retryUsesThePersistedLinkWithoutCreatingAnotherAccount() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(accounts.ensureAccount(tenant, person, EMAIL)).thenReturn(Optional.of(account));
    when(accounts.matchesAccount(tenant, person, EMAIL, account)).thenReturn(true);
    when(store.recordCreation(link)).thenReturn(true);
    when(store.findAccount(tenant, person))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(account));
    assertThat(useCase.execute(tenant, person, EMAIL).status())
        .isEqualTo(
            ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.CREATED);
    assertThat(useCase.execute(tenant, person, EMAIL).status()).isEqualTo(ALREADY_CREATED);
    assertThat(useCase.execute(tenant, person, EMAIL).status()).isEqualTo(ALREADY_CREATED);

    verify(accounts).ensureAccount(tenant, person, EMAIL);
    verify(store).recordCreation(link);
  }

  @Test
  void aMismatchedExistingAccountIsRejected() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(store.findAccount(tenant, person)).thenReturn(Optional.of(account));

    assertThat(useCase.execute(tenant, person, EMAIL).status()).isEqualTo(CONFLICT);
  }

  @Test
  void normalizesEmailBeforeProvisioningAndMatchingAnExistingAccount() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(store.findAccount(tenant, person)).thenReturn(Optional.of(account));
    when(accounts.matchesAccount(tenant, person, EMAIL, account)).thenReturn(true);

    assertThat(useCase.execute(tenant, person, "  PERSON@EXAMPLE.TEST  ").status())
        .isEqualTo(ALREADY_CREATED);
    verify(accounts).matchesAccount(tenant, person, EMAIL, account);
    verify(accounts, never()).ensureAccount(tenant, person, EMAIL);
  }

  @Test
  void anUnavailableStoreDoesNotProvisionAnAccount() {
    when(store.forPerson(eq(tenant), eq(person), any()))
        .thenThrow(new ServiceUnavailableException("database unavailable"));

    assertThatThrownBy(() -> useCase.execute(tenant, person, EMAIL))
        .isInstanceOf(ServiceUnavailableException.class);
    verifyNoInteractions(accounts);
  }
}
