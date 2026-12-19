package ec.edu.mentora.tenant.application.port.in;

import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads and corrects the data of the institution of the installation. */
public interface InstitutionUseCase {

  /**
   * The institution.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException while it is not installed
   */
  Institution read(UUID institutionId);

  /** The logo of the institution, or null when it has none. */
  @Nullable String logo(UUID institutionId);

  /** Keeps the logo; an empty one removes it. It must be acceptable to {@code Logo}. */
  void changeLogo(UUID institutionId, @Nullable UUID authorId, String logo);

  /**
   * Applies the correction and records each changed field in the history. The correction that
   * leaves the AMIE, funding, regime, district and area written also registers the institution,
   * once.
   *
   * @param institutionId the institution of the token
   * @param authorId who asked for it, or null when the token does not identify a person
   * @param correction what to change
   */
  CorrectionResult correct(UUID institutionId, @Nullable UUID authorId, Correction correction);

  /**
   * What happened to a correction.
   *
   * @param outcome whether it was applied or why not
   * @param institution the institution after the correction; null when it was not applied
   */
  record CorrectionResult(Outcome outcome, @Nullable Institution institution) {
    /** Why a correction was applied or not. */
    public enum Outcome {
      CORRECTED,
      FUNDING_CONFLICTS_WITH_MODULE,
      CLASSIFICATION_CONFLICTS_WITH_PERIODS
    }
  }
}
