package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.AccountLink;

/** Input port for linking a confirmed account to a person. */
public interface LinkAccountUseCase {
  LinkAccountResult execute(AccountLink link);
}
