package ec.edu.mentora.idn.application.account;

import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.ALREADY_CREATED;
import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.CONFLICT;
import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.CREATED;
import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.PERSON_NOT_CONFIRMED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.port.out.account.AccountCreationStorePort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.application.port.out.account.PersonRegistrationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.NewUser;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.ProvisioningOutcome;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.AccountLink;
import ec.edu.mentora.idn.domain.account.PersonName.PersonRegistration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManagePersonAccountsTest {

  private static final String EMAIL = "person@example.test";

  private final UUID tenant = UUID.randomUUID();
  private final UUID person = UUID.randomUUID();
  private final UUID account = UUID.randomUUID();
  private final NewUser user = new NewUser(person, EMAIL);
  private final AccountLink link = new AccountLink(tenant, person, account);
  private final ProviderRef ownAccounts =
      new ProviderRef(tenant, AccessProviders.ownAccountsId(tenant), ProviderKind.KEYCLOAK);
  private final PersonLookupPort people = mock(PersonLookupPort.class);
  private final UserProvisioningPort keycloak = mock(UserProvisioningPort.class);
  private final AccountCreationStorePort store = mock(AccountCreationStorePort.class);
  private final PersonRegistrationStorePort registrations =
      mock(PersonRegistrationStorePort.class);
  private final ManagePersonAccounts accounts =
      new ManagePersonAccounts(
          people, store, registrations, new AccessProviderRegistry(List.of(keycloak)));

  @BeforeEach
  void runStoreCallbacks() {
    when(keycloak.kind()).thenReturn(ProviderKind.KEYCLOAK);
    when(store.forPerson(eq(tenant), eq(person), any()))
        .thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
  }

  @Test
  void aUserWhoOnlyHasALocalAccountGetsNothingInKeycloak() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(store.isUser(tenant, person)).thenReturn(true);

    assertThat(accounts.createAccount(tenant, person, EMAIL).status()).isEqualTo(CONFLICT);

    verify(keycloak, never()).ensureUser(any(), any());
  }

  @Test
  void unknownPersonPreventsProvisioning() {
    assertThat(accounts.createAccount(tenant, person, EMAIL).status())
        .isEqualTo(PERSON_NOT_CONFIRMED);

    verify(keycloak, never()).ensureUser(any(), any());
  }

  @Test
  void retryUsesThePersistedLinkWithoutCreatingAnotherAccount() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(keycloak.ensureUser(ownAccounts, user))
        .thenReturn(new ProvisioningOutcome.Ready(account.toString()));
    when(keycloak.holds(ownAccounts, user, account.toString())).thenReturn(true);
    when(store.recordCreation(link)).thenReturn(true);
    when(store.findAccount(tenant, person))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(account));

    assertThat(accounts.createAccount(tenant, person, EMAIL).status()).isEqualTo(CREATED);
    assertThat(accounts.createAccount(tenant, person, EMAIL).status()).isEqualTo(ALREADY_CREATED);
    assertThat(accounts.createAccount(tenant, person, EMAIL).status()).isEqualTo(ALREADY_CREATED);

    verify(keycloak).ensureUser(ownAccounts, user);
    verify(store).recordCreation(link);
  }

  @Test
  void aMismatchedExistingAccountIsRejected() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(store.findAccount(tenant, person)).thenReturn(Optional.of(account));

    assertThat(accounts.createAccount(tenant, person, EMAIL).status()).isEqualTo(CONFLICT);
  }

  @Test
  void normalizesEmailBeforeProvisioningAndMatchingAnExistingAccount() {
    when(people.existsInInstitution(tenant, person)).thenReturn(true);
    when(store.findAccount(tenant, person)).thenReturn(Optional.of(account));
    when(keycloak.holds(ownAccounts, user, account.toString())).thenReturn(true);

    assertThat(accounts.createAccount(tenant, person, "  PERSON@EXAMPLE.TEST  ").status())
        .isEqualTo(ALREADY_CREATED);

    verify(keycloak).holds(ownAccounts, user, account.toString());
    verify(keycloak, never()).ensureUser(any(), any());
  }

  @Test
  void anUnavailableStoreDoesNotProvisionAnAccount() {
    when(store.forPerson(eq(tenant), eq(person), any()))
        .thenThrow(new ServiceUnavailableException("database unavailable"));

    assertThatThrownBy(() -> accounts.createAccount(tenant, person, EMAIL))
        .isInstanceOf(ServiceUnavailableException.class);

    verify(keycloak, never()).holds(any(), any(), anyString());
    verifyNoInteractions(registrations);
  }

  @Test
  void keepsWhatThePeopleServiceSaysAboutAPerson() {
    PersonRegistration registration = mock(PersonRegistration.class);

    accounts.applyRegistration(tenant, registration);

    verify(registrations).apply(tenant, registration);
  }
}
