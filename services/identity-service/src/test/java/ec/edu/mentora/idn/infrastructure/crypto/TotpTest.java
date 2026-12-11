package ec.edu.mentora.idn.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.infrastructure.crypto.EmergencySecretsConfiguration.SecondFactors.TotpSecondFactor.Base32;
import ec.edu.mentora.idn.infrastructure.crypto.EmergencySecretsConfiguration.SecondFactors.TotpSecondFactor.Totp;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The SHA-1 test values of RFC 6238, cut to six digits. */
class TotpTest {
  private static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

  @ParameterizedTest
  @CsvSource({"59,287082", "1111111109,081804", "1234567890,005924", "2000000000,279037"})
  void matchesThePublishedValues(long seconds, String code) {
    assertThat(Totp.code(SECRET, seconds / Totp.PERIOD_SECONDS)).isEqualTo(code);
  }

  @ParameterizedTest
  @CsvSource({"f,MY", "fo,MZXQ", "foo,MZXW6", "foobar,MZXW6YTBOI"})
  void encodesBase32AsRfc4648(String text, String encoded) {
    assertThat(Base32.encode(text.getBytes(StandardCharsets.US_ASCII))).isEqualTo(encoded);
  }
}
