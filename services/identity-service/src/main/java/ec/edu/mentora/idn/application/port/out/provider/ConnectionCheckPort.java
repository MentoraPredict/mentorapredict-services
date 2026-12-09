package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.domain.access.ProviderRef;

/** Tries the connection with a provider before it is offered to anybody. */
public interface ConnectionCheckPort extends AccessProviderPort {

  /** Tries the connection. A provider that cannot be reached is a result, not a failure. */
  ConnectionCheck test(ProviderRef provider);
}
