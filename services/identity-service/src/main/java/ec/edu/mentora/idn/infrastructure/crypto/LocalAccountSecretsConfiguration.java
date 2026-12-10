package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.account.PasswordBlocklistPort;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires what the credentials of the local accounts need. */
@Configuration(proxyBeanMethods = false)
class LocalAccountSecretsConfiguration {

  @Bean
  TemporaryPasswordPort temporaryPasswords() {
    return new RandomTemporaryPassword();
  }

  @Bean
  RefreshTokenPort refreshTokens() {
    return new Sha256RefreshTokens();
  }

  @Bean
  PasswordBlocklistPort passwordBlocklist() {
    return BundledPasswordBlocklist.load();
  }

  /**
   * Common and compromised passwords that come with the service, one per line, so no password or
   * part of its hash ever leaves it.
   */
  static final class BundledPasswordBlocklist implements PasswordBlocklistPort {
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
        throw new UncheckedIOException(
            "The list of common passwords could not be read", unreadable);
      }
    }

    @Override
    public boolean contains(char[] password) {
      return passwords.contains(new String(password).toLowerCase(Locale.ROOT));
    }
  }

  /**
   * Sixteen random characters in groups of four, without the ones that are easy to confuse when a
   * password is read aloud or copied by hand. That is more than 75 bits.
   */
  private static final class RandomTemporaryPassword implements TemporaryPasswordPort {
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

  /**
   * Tokens of 256 random bits. Nobody can guess one, so a fast hash is enough to store them: a slow
   * one only protects values people choose.
   */
  static final class Sha256RefreshTokens implements RefreshTokenPort {
    private static final int BYTES = 32;

    private final SecureRandom random = new SecureRandom();

    @Override
    public RefreshToken next() {
      byte[] bytes = new byte[BYTES];
      random.nextBytes(bytes);
      String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
      return new RefreshToken(value, hashOf(value));
    }

    @Override
    public String hashOf(String token) {
      try {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
      } catch (NoSuchAlgorithmException impossible) {
        throw new IllegalStateException("SHA-256 is missing", impossible);
      }
    }
  }
}
