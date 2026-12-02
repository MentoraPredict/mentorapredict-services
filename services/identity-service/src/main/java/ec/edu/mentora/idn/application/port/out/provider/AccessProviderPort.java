package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.domain.access.ProviderKind;

/**
 * An adapter of one kind of access method. What it can do is told by the other ports it implements:
 * an operation a method does not support does not exist, instead of failing when called.
 */
public interface AccessProviderPort {

  /** The kind of provider this adapter connects to. */
  ProviderKind kind();
}
