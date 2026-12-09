package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.infrastructure.keycloak.LoopbackServer;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/** Test support: issues signed tokens and publishes the public key, as Keycloak does. */
final class TestAuthority {
  static final String ISSUER = "http://issuer.test/realms/mentora";
  private static final String HEADER = "{\"alg\":\"RS256\",\"kid\":\"test-key\",\"typ\":\"JWT\"}";

  private static final TestSigningKey KEY = new TestSigningKey();
  private static final LoopbackServer KEYS = new LoopbackServer(TestKeySet.of(KEY.publicKey()));
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private TestAuthority() {}

  static String keysAddress() {
    return KEYS.url() + "/certs";
  }

  /** Claims of an administrator of the institution, ready to be altered by a test. */
  static Map<String, Object> claims(UUID institution) {
    long now = Instant.now().getEpochSecond();
    Map<String, Object> claims = new HashMap<>();
    claims.put("iss", ISSUER);
    claims.put("aud", "mentora-api");
    claims.put("sub", UUID.randomUUID().toString());
    claims.put("iat", now);
    claims.put("exp", now + 300);
    claims.put("tid", institution.toString());
    claims.put("roles", List.of("ADM"));
    return claims;
  }

  static String token(Map<String, Object> claims) {
    return KEY.sign(HEADER, JSON.writeValueAsString(claims));
  }

  /** The same header and key identifier, signed with a key that is not published. */
  static String tokenOfAnotherKey(Map<String, Object> claims) {
    return new TestSigningKey().sign(HEADER, JSON.writeValueAsString(claims));
  }

  /** A token without signature that declares the algorithm "none". */
  static String unsignedToken(Map<String, Object> claims) {
    return TokenText.encode("{\"alg\":\"none\"}")
        + "."
        + TokenText.encode(JSON.writeValueAsString(claims))
        + ".";
  }
}
