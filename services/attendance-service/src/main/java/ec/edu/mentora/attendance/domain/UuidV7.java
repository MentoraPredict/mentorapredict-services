package ec.edu.mentora.attendance.domain;

import java.security.SecureRandom;
import java.util.UUID;

/** Minimal UUIDv7 generator using the server clock and cryptographically strong random bits. */
public final class UuidV7 {

  private static final SecureRandom RANDOM = new SecureRandom();

  private UuidV7() {}

  public static UUID generar(long epochMillis) {
    byte[] random = new byte[10];
    RANDOM.nextBytes(random);

    long mostSignificant =
        ((epochMillis & 0xFFFFFFFFFFFFL) << 16)
            | 0x7000L
            | (((long) (random[0] & 0x0F)) << 8)
            | (random[1] & 0xFFL);

    long leastSignificant = 0x8000000000000000L;
    for (int index = 2; index < 10; index++) {
      leastSignificant |= (long) (random[index] & 0xFF) << ((9 - index) * 8);
    }
    return new UUID(mostSignificant, leastSignificant);
  }
}
