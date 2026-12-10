package ec.edu.mentora.idn.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.infrastructure.crypto.EmergencySecretsConfiguration.Argon2PasswordHash;
import org.junit.jupiter.api.Test;

class Argon2PasswordHashTest {
  private final Argon2PasswordHash passwords = new Argon2PasswordHash();

  @Test
  void usesArgon2idAndRecognisesOnlyTheSamePassword() {
    String hash = passwords.hash("a long enough password".toCharArray());

    assertThat(hash).startsWith("$argon2id$").contains("m=19456,t=2,p=1");
    assertThat(passwords.matches("a long enough password".toCharArray(), hash)).isTrue();
    assertThat(passwords.matches("another long password".toCharArray(), hash)).isFalse();
    assertThat(passwords.matches("a long enough password".toCharArray(), null)).isFalse();
  }
}
