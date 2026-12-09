package ec.edu.mentora.idn.application.port.out.token;

import ec.edu.mentora.idn.domain.token.VerificationKey;
import java.util.List;

/** The keys of this installation, as far as they can be told. */
public interface SigningKeyPort {

  /** The current key first; empty when no key is configured. */
  List<VerificationKey> published();
}
