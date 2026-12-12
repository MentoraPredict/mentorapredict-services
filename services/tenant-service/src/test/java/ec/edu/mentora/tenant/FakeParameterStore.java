package ec.edu.mentora.tenant;

import ec.edu.mentora.tenant.application.port.out.ParameterStorePort;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The versions of the parameters in memory, for the tests that do not need a database. */
public final class FakeParameterStore implements ParameterStorePort {
  private final Map<ParameterCode, List<ParameterVersion>> versions =
      new EnumMap<>(ParameterCode.class);

  public FakeParameterStore() {
    reset();
  }

  /** Goes back to what a new institution has: the initial value of every parameter. */
  public void reset() {
    versions.clear();
    for (ParameterCode code : ParameterCode.values()) {
      List<ParameterVersion> initial = new ArrayList<>();
      initial.add(
          new ParameterVersion(
              code,
              ParameterCatalogue.initial(code),
              ParameterCatalogue.ORIGIN,
              null,
              Instant.EPOCH,
              null));
      versions.put(code, initial);
    }
  }

  @Override
  public ParameterHistory history(UUID institutionId, ParameterCode code) {
    return new ParameterHistory(code, versions.get(code));
  }

  @Override
  public Verdict save(UUID institutionId, ParameterVersion version, LocalDate today) {
    Verdict verdict =
        ParameterRules.check(history(institutionId, version.code()), version.validFrom(), today);
    if (verdict.allowed()) {
      versions.get(version.code()).add(version);
    }
    return verdict;
  }
}
