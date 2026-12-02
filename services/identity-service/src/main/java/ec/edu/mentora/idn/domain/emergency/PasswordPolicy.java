package ec.edu.mentora.idn.domain.emergency;

/**
 * What a password of an emergency account must be. Length is what is asked: composition rules lead
 * to predictable passwords. The upper limit bounds the work of hashing it.
 */
public final class PasswordPolicy {
  public static final int MIN_LENGTH = 14;
  public static final int MAX_LENGTH = 128;

  private PasswordPolicy() {}

  public static boolean acceptable(char[] password) {
    return password.length >= MIN_LENGTH && password.length <= MAX_LENGTH;
  }
}
