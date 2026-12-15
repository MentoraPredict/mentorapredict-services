package ec.edu.mentora.tenant;

import ec.edu.mentora.tenant.application.port.out.ParameterStorePort;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.parameter.Archival;
import ec.edu.mentora.tenant.domain.parameter.ArchivedVersion;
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

  private final List<ArchivedVersion> archived = new ArrayList<>();
  private Classification classification = new Classification(Funding.PARTICULAR, null);

  public FakeParameterStore() {
    reset();
  }

  /** Goes back to what a new institution has: the initial value of every parameter. */
  public void reset() {
    classification = new Classification(Funding.PARTICULAR, null);
    versions.clear();
    archived.clear();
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

  /** How the institution is classified, which decides what its periods may be. */
  public void classify(Classification classification) {
    this.classification = classification;
  }

  /** Adds a version without asking the rules, to start from a state the use cases cannot reach. */
  public void seed(ParameterVersion version) {
    versions.get(version.code()).add(version);
  }

  @Override
  public ParameterHistory history(UUID institutionId, ParameterCode code) {
    return new ParameterHistory(code, versions.get(code));
  }

  @Override
  public List<ArchivedVersion> archived(UUID institutionId, ParameterCode code) {
    return archived.stream().filter(each -> each.version().code() == code).toList();
  }

  @Override
  public Verdict archive(
      UUID institutionId, ParameterCode code, LocalDate validFrom, Archival archival) {
    Verdict verdict =
        ParameterRules.checkArchive(history(institutionId, code), validFrom, archival.today());
    if (verdict.allowed()) {
      ParameterVersion version =
          versions.get(code).stream()
              .filter(each -> each.validFrom().equals(validFrom))
              .findFirst()
              .orElseThrow();
      versions.get(code).remove(version);
      archived.add(new ArchivedVersion(version, archival.authorId(), archival.at()));
    }
    return verdict;
  }

  @Override
  public Verdict save(UUID institutionId, ParameterVersion version, LocalDate today) {
    Verdict verdict =
        ParameterRules.check(
            history(institutionId, version.code()), version, classification, today);
    if (verdict.allowed()) {
      versions.get(version.code()).add(version);
    }
    return verdict;
  }
}
