package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import java.security.SecureRandom;

/**
 * Sixteen random characters in groups of four, without the ones that are easy to confuse when a
 * password is read aloud or copied by hand. That is more than 75 bits.
 */
final class RandomTemporaryPassword implements TemporaryPasswordPort {
  private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789";
  private static final int GROUPS = 4;
  private static final int GROUP_LENGTH = 4;

  private final SecureRandom random = new SecureRandom();

  @Override
  public char[] next() {
    char[] password = new char[GROUPS * (GROUP_LENGTH + 1) - 1];
    for (int index = 0; index < password.length; index++) {
      boolean separator = index % (GROUP_LENGTH + 1) == GROUP_LENGTH;
      password[index] = separator ? '-' : ALPHABET.charAt(random.nextInt(ALPHABET.length()));
    }
    return password;
  }
}
