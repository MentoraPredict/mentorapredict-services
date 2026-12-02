package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.port.in.account.LinkAccountResult;
import ec.edu.mentora.idn.domain.account.AccountLink;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LinkAccountTest {
  private final AccountLink link =
      new AccountLink(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

  @Test
  void storesConfirmedAccountAndPersonForInstitution() {
    var useCase =
        new LinkAccount(
            (tenant, person) ->
                tenant.equals(link.institutionId()) && person.equals(link.personId()),
            (tenant, account) ->
                tenant.equals(link.institutionId()) && account.equals(link.keycloakUserId()),
            candidate -> candidate.equals(link));
    assertThat(useCase.execute(link)).isEqualTo(LinkAccountResult.CREATED);
  }

  @Test
  void unconfirmedPersonStopsBeforeAccountOrStorage() {
    var useCase =
        new LinkAccount(
            (tenant, person) -> false,
            (tenant, account) -> {
              throw new AssertionError("account lookup must not run");
            },
            candidate -> {
              throw new AssertionError("storage must not run");
            });
    assertThat(useCase.execute(link)).isEqualTo(LinkAccountResult.PERSON_NOT_CONFIRMED);
  }

  @Test
  void unconfirmedAccountIsNotStored() {
    var useCase =
        new LinkAccount(
            (tenant, person) -> true,
            (tenant, account) -> false,
            candidate -> {
              throw new AssertionError("storage must not run");
            });
    assertThat(useCase.execute(link)).isEqualTo(LinkAccountResult.ACCOUNT_NOT_CONFIRMED);
  }

  @Test
  void duplicateIsReportedByAtomicRepository() {
    AtomicInteger calls = new AtomicInteger();
    var useCase =
        new LinkAccount(
            (tenant, person) -> true,
            (tenant, account) -> true,
            candidate -> calls.getAndIncrement() == 0);
    assertThat(useCase.execute(link)).isEqualTo(LinkAccountResult.CREATED);
    assertThat(useCase.execute(link)).isEqualTo(LinkAccountResult.ALREADY_LINKED);
  }

  @Test
  void lookupFailureDoesNotCreateLink() {
    var useCase =
        new LinkAccount(
            (tenant, person) -> {
              throw new IllegalStateException("unavailable");
            },
            (tenant, account) -> true,
            candidate -> {
              throw new AssertionError("storage must not run");
            });
    assertThatThrownBy(() -> useCase.execute(link)).isInstanceOf(IllegalStateException.class);
  }
}
