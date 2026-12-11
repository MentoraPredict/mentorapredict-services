package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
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
    if (ModuleCatalogue.conflictsWithFunding(
        store.modules(institutionId), next.classification().funding())) {
      return new CorrectionResult(CorrectionResult.Outcome.FUNDING_CONFLICTS_WITH_MODULE, null);
    }
    List<FieldChange> changes = current.profile().changesTo(next);
    if (changes.isEmpty()) {
      return new CorrectionResult(CorrectionResult.Outcome.CORRECTED, current);
    }
    Institution corrected = current.withProfile(next);
    store.correct(corrected, changes, authorId, clock.instant());
    return new CorrectionResult(CorrectionResult.Outcome.CORRECTED, corrected);
  }
}
