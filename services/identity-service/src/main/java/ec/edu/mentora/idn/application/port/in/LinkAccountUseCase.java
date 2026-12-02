package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.AccountLink;

/** Input port for linking a confirmed account to a person. */
public interface LinkAccountUseCase {
  LinkAccountResult execute(AccountLink link);
}
