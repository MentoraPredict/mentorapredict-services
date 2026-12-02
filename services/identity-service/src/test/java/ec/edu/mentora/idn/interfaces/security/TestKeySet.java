package ec.edu.mentora.idn.interfaces.security;

import com.sun.net.httpserver.HttpHandler;
import java.math.BigInteger;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;

/** Answers every request with a JWKS that holds one public key. */
final class TestKeySet {

  private TestKeySet() {}

  static HttpHandler of(RSAPublicKey key) {
    byte[] body =
        TokenText.bytes(
            "{\"keys\":[{\"kty\":\"RSA\",\"use\":\"sig\",\"alg\":\"RS256\",\"kid\":\"test-key\","
                + "\"n\":\""
                + unsigned(key.getModulus())
                + "\",\"e\":\""
                + unsigned(key.getPublicExponent())
                + "\"}]}");
    return exchange -> {
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    };
  }

  private static String unsigned(BigInteger value) {
    byte[] bytes = value.toByteArray();
    return TokenText.encode(bytes[0] == 0 ? Arrays.copyOfRange(bytes, 1, bytes.length) : bytes);
  }
}
