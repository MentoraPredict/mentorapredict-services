package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.time.LocalDate;
import java.util.UUID;

/** Where the versions of the parameters are kept. They are only added, never changed. */
public interface ParameterStorePort {

  /** Every version of a parameter of the institution. */
  ParameterHistory history(UUID institutionId, ParameterCode code);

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
