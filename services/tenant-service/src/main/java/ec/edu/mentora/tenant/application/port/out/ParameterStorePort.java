package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.parameter.Archival;
import ec.edu.mentora.tenant.domain.parameter.ArchivedVersion;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Where the versions of the parameters are kept. They are only added, never changed. */
public interface ParameterStorePort {

  /** The versions of a parameter of the institution that count, without the archived ones. */
  ParameterHistory history(UUID institutionId, ParameterCode code);

  /** The versions that were archived, oldest archival first. */
  List<ArchivedVersion> archived(UUID institutionId, ParameterCode code);

  /**
   * Asks the rules whether the version that starts on the day can be archived, with the institution
   * locked so that a change made at the same time cannot slip past them. When it can, records that
   * it was archived and leaves the version where it is.
   *
   * @return the answer of the rules; the version was archived only when it is allowed
   */
  Verdict archive(UUID institutionId, ParameterCode code, LocalDate validFrom, Archival archival);

  /**
   * Asks the rules whether the version can be saved, with the institution locked so that two
   * requests cannot add versions that break the rules together. When it can, saves it.
   *
   * @param institutionId the institution
   * @param version what to add
   * @param today today in the time zone of the institution
   * @return the answer of the rules; the version was saved only when it is allowed
   */
  Verdict save(UUID institutionId, ParameterVersion version, LocalDate today);
}
