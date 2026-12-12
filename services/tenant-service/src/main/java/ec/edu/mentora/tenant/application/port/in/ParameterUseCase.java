package ec.edu.mentora.tenant.application.port.in;

import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory.Dated;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterValue;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads the parameters of the institution and adds versions to them. */
public interface ParameterUseCase {

  /**
   * Every parameter with the version that applies today and the ones that start later.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException while it is not installed
   */
  List<Current> list(UUID institutionId);

  /**
   * The version that applied on a day, or empty when the day is before the first one.
   *
   * @param day the day of the fact; today when null
   */
  Optional<Dated> valueAt(UUID institutionId, ParameterCode code, @Nullable LocalDate day);

  /** Every version of the parameter, from the oldest. */
  ParameterHistory history(UUID institutionId, ParameterCode code);

  /**
   * Adds a version if the rules allow it, recording who did it. Nothing already saved changes.
   *
   * @param institutionId the institution of the token
   * @param authorId who asked for it, or null when the token does not identify a person
   * @param code the parameter
   * @param request what to add
   */
  ChangeResult change(
      UUID institutionId, @Nullable UUID authorId, ParameterCode code, NewVersion request);

  /**
   * What the caller wants a parameter to become.
   *
   * @param value the new value, of the kind of the parameter
   * @param validFrom the first day it applies
   * @param supportingDocument optional text that backs the change
   */
  record NewVersion(
      ParameterValue value, LocalDate validFrom, @Nullable String supportingDocument) {
    /**
     * Refuses a supporting document that is only spaces or too long.
     *
     * @throws IllegalArgumentException when the document is not useful
     */
    public NewVersion {
      ParameterVersion.requireUsefulDocument(supportingDocument);
    }
  }

  /**
   * A parameter as it is today.
   *
   * @param code the parameter
   * @param current the version that applies today; null when none does yet
   * @param scheduled the versions that start later, the nearest first
   */
  record Current(ParameterCode code, @Nullable Dated current, List<Dated> scheduled) {
    /** Keeps its own copy of the versions, so nobody can change them afterwards. */
    public Current {
      scheduled = List.copyOf(scheduled);
    }
  }

  /**
   * What happened to a request to add a version.
   *
   * @param verdict whether it was added or why not
   * @param added the version as it is now; null when it was not added
   */
  record ChangeResult(Verdict verdict, @Nullable Dated added) {}
}
