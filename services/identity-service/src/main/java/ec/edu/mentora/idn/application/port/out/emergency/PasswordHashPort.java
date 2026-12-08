package ec.edu.mentora.idn.application.port.out.emergency;

import org.jspecify.annotations.Nullable;

/** Hashes passwords slowly, on purpose. */
public interface PasswordHashPort {
  String hash(char[] password);

  /**
   * Tells whether the password has that hash. Without a hash the answer is false after the same
   * work, so the time taken does not reveal whether an account exists.
   */
  boolean matches(char[] password, @Nullable String hash);
}
