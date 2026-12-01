package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Without an issuer, as QA is today, the service starts and its business routes stay closed. */
@ApiTest
class UnconfiguredAccessTest {
  @Autowired private TestApi api;

  @Test
  void noTokenIsAccepted() {
    String token = TestAuthority.token(TestAuthority.claims(UUID.randomUUID()));

    assertThat(api.call("POST", "/v1/accounts", token).status()).isEqualTo(401);
    assertThat(api.call("POST", "/v1/accounts", "").status()).isEqualTo(401);
    assertThat(api.call("GET", "/actuator/health", "").status()).isEqualTo(200);
  }
}
