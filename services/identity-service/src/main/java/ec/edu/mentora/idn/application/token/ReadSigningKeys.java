package ec.edu.mentora.idn.application.token;

import ec.edu.mentora.idn.application.port.in.token.ReadSigningKeysUseCase;
import ec.edu.mentora.idn.application.port.out.token.SigningKeyPort;
import ec.edu.mentora.idn.domain.token.AccessGrant.VerificationKey;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;

/** Tells the public keys of the installation. */
@UseCase
public final class ReadSigningKeys implements ReadSigningKeysUseCase {
  private final SigningKeyPort keys;

  public ReadSigningKeys(SigningKeyPort keys) {
    this.keys = keys;
  }

  @Override
  public List<VerificationKey> execute() {
    return keys.published();
  }
}
