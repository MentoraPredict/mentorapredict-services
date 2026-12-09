package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.SignInRecord;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Audits the uses of passwords and sessions. Every method may fail with {@link
 * ServiceUnavailableException} when the storage cannot answer.
 */
public interface SignInRecordPort {

  /** Saves the record, with the address it came from when there is one. */
  void save(UUID institutionId, SignInRecord entry, @Nullable String source);

  /** How many attempts from that address were refused after that moment. */
  int refusalsFrom(UUID institutionId, String source, Instant moment);
}
