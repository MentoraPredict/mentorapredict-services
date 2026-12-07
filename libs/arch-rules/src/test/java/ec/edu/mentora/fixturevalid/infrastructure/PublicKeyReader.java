package ec.edu.mentora.fixturevalid.infrastructure;

import java.security.interfaces.RSAPublicKey;

/** An adapter using a JDK package called {@code interfaces}, which is not a layer. */
public final class PublicKeyReader {
  public int bits(RSAPublicKey key) {
    return key.getModulus().bitLength();
  }
}
