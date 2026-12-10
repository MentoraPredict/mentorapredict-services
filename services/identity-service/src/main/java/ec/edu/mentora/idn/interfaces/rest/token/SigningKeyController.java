package ec.edu.mentora.idn.interfaces.rest.token;

import ec.edu.mentora.idn.application.port.in.token.ReadSigningKeysUseCase;
import ec.edu.mentora.idn.domain.token.AccessGrant.VerificationKey;
import ec.edu.mentora.idn.interfaces.rest.api.SigningKeysApi;
import ec.edu.mentora.idn.interfaces.rest.model.JsonWebKey;
import ec.edu.mentora.idn.interfaces.rest.model.JsonWebKeySet;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Publishes the keys other services need to verify the tokens of identity-service. */
@RestController
public class SigningKeyController implements SigningKeysApi {
  private final ReadSigningKeysUseCase keys;

  public SigningKeyController(ReadSigningKeysUseCase keys) {
    this.keys = keys;
  }

  @Override
  public ResponseEntity<JsonWebKeySet> readSigningKeys() {
    return ResponseEntity.ok(
        new JsonWebKeySet(keys.execute().stream().map(SigningKeyController::view).toList()));
  }

  private static JsonWebKey view(VerificationKey key) {
    return new JsonWebKey("RSA", key.keyId(), key.modulus(), key.exponent())
        .use("sig")
        .alg("RS256");
  }
}
