package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import java.nio.CharBuffer;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Argon2id with 19 MiB of memory, two iterations and one thread. */
final class Argon2PasswordHash implements PasswordHashPort {
  private final PasswordEncoder encoder = new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
  private volatile @Nullable String decoy;

  @Override
  public String hash(char[] password) {
    String hash = encoder.encode(CharBuffer.wrap(password));
    if (hash == null) {
      throw new IllegalStateException("The password could not be hashed");
    }
    return hash;
  }

  @Override
  public boolean matches(char[] password, @Nullable String hash) {
    boolean right = encoder.matches(CharBuffer.wrap(password), hash == null ? decoy() : hash);
    return hash != null && right;
  }

  /** A hash nobody knows the password of, to spend the same time on a missing account. */
  private String decoy() {
    String known = decoy;
    if (known == null) {
      known = hash(UUID.randomUUID().toString().toCharArray());
      decoy = known;
    }
    return known;
  }
}
