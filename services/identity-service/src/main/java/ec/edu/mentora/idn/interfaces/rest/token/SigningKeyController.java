package ec.edu.mentora.idn.interfaces.rest.token;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import ec.edu.mentora.idn.interfaces.rest.api.SigningKeysApi;
import ec.edu.mentora.idn.interfaces.rest.model.JsonWebKey;
import ec.edu.mentora.idn.interfaces.rest.model.JsonWebKeySet;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Publishes the keys other services need to verify the tokens of identity-service. */
@RestController
public class SigningKeyController implements SigningKeysApi {
  private final JWKSet published;

  public SigningKeyController(JWKSet published) {
    this.published = published;
  }

  @Override
  public ResponseEntity<JsonWebKeySet> readSigningKeys() {
    return ResponseEntity.ok(
        new JsonWebKeySet(
            published.getKeys().stream().map(key -> view((RSAKey) key.toPublicJWK())).toList()));
  }

  private static JsonWebKey view(RSAKey key) {
    return new JsonWebKey(
            "RSA", key.getKeyID(), key.getModulus().toString(), key.getPublicExponent().toString())
        .use("sig")
        .alg("RS256");
  }
}
