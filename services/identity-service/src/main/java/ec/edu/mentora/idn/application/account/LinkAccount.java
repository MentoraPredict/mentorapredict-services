package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.LinkAccountResult;
import ec.edu.mentora.idn.application.port.in.account.LinkAccountUseCase;
import ec.edu.mentora.idn.application.port.out.account.AccountLinkRepositoryPort;
import ec.edu.mentora.idn.application.port.out.account.AccountLookupPort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.domain.account.AccountLink;
import java.util.Objects;

/** Links confirmed identities only; authentication and invitations are separate concerns. */
public final class LinkAccount implements LinkAccountUseCase {
  private final PersonLookupPort people;
  private final AccountLookupPort accounts;
  private final AccountLinkRepositoryPort links;

  public LinkAccount(
      PersonLookupPort people, AccountLookupPort accounts, AccountLinkRepositoryPort links) {
    this.people = Objects.requireNonNull(people);
    this.accounts = Objects.requireNonNull(accounts);
    this.links = Objects.requireNonNull(links);
  }

  @Override
  public LinkAccountResult execute(AccountLink link) {
    Objects.requireNonNull(link);
    if (!people.existsInInstitution(link.institutionId(), link.personId())) {
      return LinkAccountResult.PERSON_NOT_CONFIRMED;
    }
    if (!accounts.existsInInstitution(link.institutionId(), link.keycloakUserId())) {
      return LinkAccountResult.ACCOUNT_NOT_CONFIRMED;
    }
    return links.saveIfAbsent(link) ? LinkAccountResult.CREATED : LinkAccountResult.ALREADY_LINKED;
  }
}
