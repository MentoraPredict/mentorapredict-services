package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.domain.institution.Logo;
import org.junit.jupiter.api.Test;

class LogoTest {

  @Test
  void anHttpsAddressASmallImageAndTheRemovalAreAccepted() {
    assertThat(Logo.acceptable("")).isTrue();
    assertThat(Logo.acceptable("https://example.org/logo.png")).isTrue();
    assertThat(Logo.acceptable("data:image/png;base64,iVBORw0KGgo=")).isTrue();
  }

  @Test
  void anyOtherSourceAndAnOversizedImageAreRefused() {
    assertThat(Logo.acceptable("http://example.org/logo.png")).isFalse();
    assertThat(Logo.acceptable("javascript:alert(1)")).isFalse();
    assertThat(Logo.acceptable("data:image/svg+xml;base64,PHN2Zz4=")).isFalse();
    assertThat(Logo.acceptable("https://" + "a".repeat(Logo.MAX_LENGTH))).isFalse();
  }
}
