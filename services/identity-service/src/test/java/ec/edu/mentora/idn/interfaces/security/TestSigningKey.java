package ec.edu.mentora.idn.interfaces.security;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;

/** A throwaway RSA key that signs test tokens with RS256. */
final class TestSigningKey {
  private final KeyPair pair;

  TestSigningKey() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      pair = generator.generateKeyPair();
    } catch (GeneralSecurityException failure) {
      throw new IllegalStateException(failure);
    }
  }

  RSAPublicKey publicKey() {
    return (RSAPublicKey) pair.getPublic();
  }

  /** A signed token in compact form for the header and payload given as JSON. */
  String sign(String header, String payload) {
    String content = TokenText.encode(header) + "." + TokenText.encode(payload);
    try {
      Signature signature = Signature.getInstance("SHA256withRSA");
      signature.initSign(pair.getPrivate());
      signature.update(TokenText.bytes(content));
      return content + "." + TokenText.encode(signature.sign());
    } catch (GeneralSecurityException failure) {
      throw new IllegalStateException(failure);
    }
  }
}
