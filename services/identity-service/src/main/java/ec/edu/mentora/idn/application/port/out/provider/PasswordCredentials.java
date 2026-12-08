package ec.edu.mentora.idn.application.port.out.provider;

import java.util.Arrays;
import java.util.Objects;

/** A username and password on their way to be checked. It never prints either of them. */
public final class PasswordCredentials implements AutoCloseable {
  private final String username;
  private final char[] password;

  public PasswordCredentials(String username, char[] password) {
    this.username = Objects.requireNonNull(username, "username");
    this.password = password.clone();
  }

  public String username() {
    return username;
  }

  /** A copy of the password; whoever asks for it must erase it after use. */
  public char[] password() {
    return password.clone();
  }

  /** Erases the password kept here. */
  @Override
  public void close() {
    Arrays.fill(password, '\0');
  }

  @Override
  public String toString() {
    return "PasswordCredentials[redacted]";
  }
}
