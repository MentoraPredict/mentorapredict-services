package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.SecondFactorEnrollment;
import ec.edu.mentora.idn.infrastructure.crypto.ProviderSecretProtection.SecretSeal;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Wires what protects the credentials of the emergency accounts. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmergencySettings.class)
class EmergencySecretsConfiguration {

  @Bean
  PasswordHashPort passwordHash() {
    return new Argon2PasswordHash();
  }

  @Bean
  SecondFactorPort secondFactor(EmergencySettings settings) {
    return SecondFactors.of(settings);
  }

  /** Argon2id with 19 MiB of memory, two iterations and one thread. */
  static final class Argon2PasswordHash implements PasswordHashPort {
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

  /** Chooses the second factor of the installation from its settings. */
  static final class SecondFactors {
    private SecondFactors() {}

    static SecondFactorPort of(EmergencySettings settings) {
      return settings.secretsKeyFile().isBlank()
          ? new NotConfigured()
          : new TotpSecondFactor(new SecretSeal(key(settings.secretsKeyFile())));
    }

    private static byte[] key(String file) {
      try {
        String text = Files.readString(Path.of(file), StandardCharsets.US_ASCII);
        return Base64.getDecoder().decode(text.strip());
      } catch (IOException | IllegalArgumentException unreadable) {
        throw new IllegalStateException("Cannot read the key " + file, unreadable);
      }
    }

    /** Without a key there are no emergency accounts. */
    private static final class NotConfigured implements SecondFactorPort {
      @Override
      public SecondFactorEnrollment enrol(UUID accountId, String accountName) {
        throw unavailable();
      }

      @Override
      public OptionalLong matchingStep(UUID accountId, String sealed, String code, Instant moment) {
        throw unavailable();
      }

      private static ServiceUnavailableException unavailable() {
        return new ServiceUnavailableException("Emergency accounts are not configured");
      }
    }

    /**
     * Second factor with an authenticator application. One step of clock difference is tolerated.
     */
    static final class TotpSecondFactor implements SecondFactorPort {
      private static final int SECRET_BYTES = 20;
      private static final String ISSUER = "MentoraPredict";

      private final SecretSeal seal;
      private final SecureRandom random = new SecureRandom();

      TotpSecondFactor(SecretSeal seal) {
        this.seal = seal;
      }

      @Override
      public SecondFactorEnrollment enrol(UUID accountId, String accountName) {
        byte[] secret = new byte[SECRET_BYTES];
        random.nextBytes(secret);
        try {
          String text = Base32.encode(secret);
          // Account names only have letters, digits, dots, hyphens and underscores.
          String uri =
              "otpauth://totp/"
                  + ISSUER
                  + ":"
                  + accountName
                  + "?secret="
                  + text
                  + "&issuer="
                  + ISSUER;
          return new SecondFactorEnrollment(seal.seal(secret, accountId.toString()), text, uri);
        } finally {
          Arrays.fill(secret, (byte) 0);
        }
      }

      @Override
      public OptionalLong matchingStep(UUID accountId, String sealed, String code, Instant moment) {
        byte[] secret = seal.open(sealed, accountId.toString());
        try {
          long now = moment.getEpochSecond() / Totp.PERIOD_SECONDS;
          OptionalLong found = OptionalLong.empty();
          for (long step = now - 1; step <= now + 1; step++) {
            if (same(Totp.code(secret, step), code)) {
              found = OptionalLong.of(step);
            }
          }
          return found;
        } finally {
          Arrays.fill(secret, (byte) 0);
        }
      }

      private static boolean same(String expected, String given) {
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
      }

      /**
       * Time-based one-time codes of RFC 6238 with the parameters authenticator applications use:
       * HMAC with SHA-1, 30 seconds and six digits.
       */
      static final class Totp {
        static final int PERIOD_SECONDS = 30;
        private static final int MODULUS = 1_000_000;

        private Totp() {}

        // HMAC-SHA-1 is what RFC 6238 and the authenticator applications use.
        @SuppressWarnings("java:S4790")
        static String code(byte[] secret, long step) {
          try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ByteBuffer.wrap(hash, offset, Integer.BYTES).getInt() & 0x7fffffff;
            return String.format(Locale.ROOT, "%06d", binary % MODULUS);
          } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
          }
        }
      }

      /** Base32 of RFC 4648 without padding, the form authenticator applications read. */
      static final class Base32 {
        private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        private static final int BITS = 5;

        private Base32() {}

        static String encode(byte[] data) {
          StringBuilder text = new StringBuilder();
          int buffer = 0;
          int held = 0;
          for (byte value : data) {
            buffer = (buffer << Byte.SIZE) | (value & 0xff);
            held += Byte.SIZE;
            while (held >= BITS) {
              held -= BITS;
              text.append(ALPHABET.charAt((buffer >> held) & 0x1f));
            }
          }
          if (held > 0) {
            text.append(ALPHABET.charAt((buffer << (BITS - held)) & 0x1f));
          }
          return text.toString();
        }
      }
    }
  }
}
