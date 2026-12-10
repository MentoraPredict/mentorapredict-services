package ec.edu.mentora.idn.interfaces.security;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** Points the service to the test authority. */
final class TestAuthorityInitializer
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {

  @Override
  public void initialize(ConfigurableApplicationContext context) {
    TestPropertyValues.of(
            "mentora.security.access-token.issuer=" + TestAuthority.ISSUER,
            "mentora.security.access-token.jwks-uri=" + TestAuthority.keysAddress())
        .applyTo(context);
  }
}
