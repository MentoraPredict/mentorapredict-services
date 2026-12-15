package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads and corrects the institution, keeping the history of what changed. */
@UseCase
public final class ManageInstitution implements InstitutionUseCase {
  private final InstitutionStorePort store;
  private final Clock clock;

  public ManageInstitution(InstitutionStorePort store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  @Override
  public Institution read(UUID institutionId) {
    return store
        .find(institutionId)
        .orElseThrow(() -> new ServiceUnavailableException("The institution is not installed"));
  }

  @Override
  public CorrectionResult correct(
      UUID institutionId, @Nullable UUID authorId, Correction correction) {
    Institution current = read(institutionId);
    InstitutionProfile next = current.profile().correctedWith(correction);
    List<FieldChange> changes = current.profile().changesTo(next);
    if (changes.isEmpty()) {
      return new CorrectionResult(CorrectionResult.Outcome.CORRECTED, current);
    }
    Institution corrected = current.withProfile(next);
    // The store checks the funding against the modules and the periods under a lock: looking at
    // them here would
    // leave a gap in which another request could turn on a module that the new funding forbids.
    return switch (store.correct(corrected, changes, authorId, clock.instant())) {
      case SAVED -> new CorrectionResult(CorrectionResult.Outcome.CORRECTED, corrected);
      case FUNDING_CONFLICTS_WITH_MODULE ->
          new CorrectionResult(CorrectionResult.Outcome.FUNDING_CONFLICTS_WITH_MODULE, null);
      case CLASSIFICATION_CONFLICTS_WITH_PERIODS ->
          new CorrectionResult(
              CorrectionResult.Outcome.CLASSIFICATION_CONFLICTS_WITH_PERIODS, null);
    };
  }
}
