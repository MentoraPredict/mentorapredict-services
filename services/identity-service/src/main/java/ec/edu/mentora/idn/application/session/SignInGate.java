package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * What is asked before looking at an account: that the method is offered and that the address has
 * not had too many attempts refused.
 */
@UseCase
public final class SignInGate {
  /** How far back the refused attempts of an address count. */
  public static final Duration WINDOW = Duration.ofMinutes(15);

  private final SignInMethods method;
  private final SignInRecordPort records;
  private final int refusalsPerAddress;
  private final Clock clock;

  public SignInGate(
      SignInMethods method, SignInRecordPort records, SignInLimits limits, Clock clock) {
    this.method = method;
    this.records = records;
    this.refusalsPerAddress = limits.refusalsPerAddress();
    this.clock = clock;
  }

  boolean closedTo(UUID institutionId, String address) {
    return records.refusalsFrom(institutionId, address, clock.instant().minus(WINDOW))
        >= refusalsPerAddress;
  }

  boolean offers(UUID institutionId, UUID methodId) {
    return method.localOfferedAs(institutionId, methodId);
  }

  /** How many refused sign-ins one address may have within the window before it has to wait. */
  public record SignInLimits(int refusalsPerAddress) {}
}
