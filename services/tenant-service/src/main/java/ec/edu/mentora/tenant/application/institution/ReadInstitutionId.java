package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.ReadInstitutionIdUseCase;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;

/**
 * Reads the identifier once and keeps it, since it never changes. While the institution is not
 * installed nothing is kept, so a later request tries again.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class ReadInstitutionId implements ReadInstitutionIdUseCase {
  private final InstitutionStorePort store;
  private final AtomicReference<@Nullable UUID> known = new AtomicReference<>();

  public ReadInstitutionId(InstitutionStorePort store) {
    this.store = store;
  }

  @Override
  public UUID institutionId() {
    UUID institution = known.get();
    if (institution == null) {
      institution =
          store
              .installedId()
              .orElseThrow(
                  () -> new ServiceUnavailableException("The institution is not installed"));
      known.set(institution);
    }
    return institution;
  }
}
