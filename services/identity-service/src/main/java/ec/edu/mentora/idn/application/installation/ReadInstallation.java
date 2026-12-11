package ec.edu.mentora.idn.application.installation;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.application.port.out.installation.InstallationStorePort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;

/**
 * Reads the identifier once and keeps it, since it never changes. A failed read is not kept, so a
 * later request tries again.
 */
@UseCase
public final class ReadInstallation implements ReadInstallationUseCase {
  private final InstallationStorePort store;
  private final AtomicReference<@Nullable UUID> known = new AtomicReference<>();

  public ReadInstallation(InstallationStorePort store) {
    this.store = store;
  }

  @Override
  public UUID institutionId() {
    UUID institution = known.get();
    if (institution == null) {
      institution = store.institutionId();
      known.set(institution);
    }
    return institution;
  }
}
