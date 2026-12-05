package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.account.PasswordBlocklistPort;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Common and compromised passwords that come with the service, one per line, so no password or part
 * of its hash ever leaves it.
 */
final class BundledPasswordBlocklist implements PasswordBlocklistPort {
  static final String RESOURCE = "/security/common-passwords.txt";

  private final Set<String> passwords;

  private BundledPasswordBlocklist(Set<String> passwords) {
    this.passwords = passwords;
  }

  static BundledPasswordBlocklist load() {
    try (InputStream stream =
            Objects.requireNonNull(
                BundledPasswordBlocklist.class.getResourceAsStream(RESOURCE), RESOURCE);
        BufferedReader lines =
            new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
      return new BundledPasswordBlocklist(
          lines
              .lines()
              .map(line -> line.strip().toLowerCase(Locale.ROOT))
              .filter(line -> !line.isEmpty() && !line.startsWith("#"))
              .collect(Collectors.toUnmodifiableSet()));
    } catch (IOException unreadable) {
      throw new UncheckedIOException("The list of common passwords could not be read", unreadable);
    }
  }

  @Override
  public boolean contains(char[] password) {
    return passwords.contains(new String(password).toLowerCase(Locale.ROOT));
  }
}
