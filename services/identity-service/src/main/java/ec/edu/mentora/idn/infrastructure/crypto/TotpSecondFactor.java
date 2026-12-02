package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorEnrollment;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.OptionalLong;
import java.util.UUID;

/** Second factor with an authenticator application. One step of clock difference is tolerated. */
final class TotpSecondFactor implements SecondFactorPort {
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
          "otpauth://totp/" + ISSUER + ":" + accountName + "?secret=" + text + "&issuer=" + ISSUER;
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
}
