package ec.edu.mentora.idn.application.port.in.token;

import ec.edu.mentora.idn.domain.token.AccessGrant.VerificationKey;
import java.util.List;

/** The keys that verify the access tokens identity-service signs. */
public interface ReadSigningKeysUseCase {

  /** Empty when this installation signs no token. */
  List<VerificationKey> execute();
}
