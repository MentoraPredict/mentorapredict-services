package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.AccountLink;

/** Stores account links without exposing the persistence technology. */
public interface AccountLinkRepositoryPort {
  /** Saves atomically, enforcing one link per person and account within an institution. */
  boolean saveIfAbsent(AccountLink link);
}
