package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.out.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.SecondFactorEnrollment;
import ec.edu.mentora.idn.application.port.out.SecondFactorPort;
import java.time.Instant;
import java.util.OptionalLong;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A transparent hash and a code that is valid for the minute it names. */
final class EmergencyFakes implements PasswordHashPort, SecondFactorPort {

  @Override
  public String hash(char[] password) {
    return "hash:" + String.valueOf(password);
  }

  @Override
  public boolean matches(char[] password, @Nullable String hash) {
    return hash(password).equals(hash);
  }

  @Override
  public SecondFactorEnrollment enrol(UUID accountId, String accountName) {
    return new SecondFactorEnrollment("sealed", "SECRET", "otpauth://totp/" + accountName);
  }

  @Override
  public OptionalLong matchingStep(UUID accountId, String sealed, String code, Instant moment) {
    long step = moment.getEpochSecond() / 60;
    return code.equals(Long.toString(step)) ? OptionalLong.of(step) : OptionalLong.empty();
  }
}
