package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.tenant.application.port.out.ParameterStorePort;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.parameter.Archival;
import ec.edu.mentora.tenant.domain.parameter.ArchivedVersion;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Keeps the versions of the parameters in PostgreSQL, under row level security. */
final class JdbcParameterStore implements ParameterStorePort {
  private final InstitutionJdbc db;

  JdbcParameterStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public ParameterHistory history(UUID institutionId, ParameterCode code) {
    return inInstitution(institutionId, () -> ParameterRows.read(db, institutionId, code));
  }

  @Override
  public List<ArchivedVersion> archived(UUID institutionId, ParameterCode code) {
    return inInstitution(institutionId, () -> ParameterRows.readArchived(db, institutionId, code));
  }

  @Override
  public Verdict archive(
      UUID institutionId, ParameterCode code, LocalDate validFrom, Archival archival) {
    return inInstitution(
        institutionId,
        () -> {
          // The institution is locked first, as in every other change.
          lockedClassification(institutionId);
          ParameterHistory history = ParameterRows.read(db, institutionId, code);
          Verdict verdict = ParameterRules.checkArchive(history, validFrom, archival.today());
          if (verdict.allowed()) {
            ParameterVersion target =
                history.all().stream()
                    .map(dated -> dated.version())
                    .filter(version -> version.validFrom().equals(validFrom))
                    .findFirst()
                    .orElseThrow();
            ParameterRows.archive(db, institutionId, target, archival);
          }
          return verdict;
        });
  }

  @Override
  public Verdict save(UUID institutionId, ParameterVersion version, LocalDate today) {
    return inInstitution(
        institutionId,
        () -> {
          // The institution is locked first, as in every other change, so two requests wait for
          // each other instead of blocking each other.
          Classification classification = lockedClassification(institutionId);
          ParameterHistory history = ParameterRows.read(db, institutionId, version.code());
          Verdict verdict = ParameterRules.check(history, version, classification, today);
          if (verdict.allowed()) {
            ParameterRows.insert(db, institutionId, version);
          }
          return verdict;
        });
  }

  /** How the institution is classified, with its row locked against any other change. */
  private Classification lockedClassification(UUID institutionId) {
    return db
        .jdbc()
        .query(
            "select funding, education_model, offer_type from ten.institution"
                + " where tenant_id = ? for update",
            (row, number) ->
                new Classification(
                    JdbcInstitutionStore.parse(Funding.class, row.getString("funding")),
                    null,
                    JdbcInstitutionStore.parse(
                        EducationModel.class, row.getString("education_model")),
                    JdbcInstitutionStore.parse(OfferType.class, row.getString("offer_type"))),
            institutionId)
        .stream()
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("The institution is not installed"));
  }

  private <T> T inInstitution(UUID institutionId, Supplier<T> operation) {
    return TenantScope.enTenant(institutionId, () -> db.run(institutionId, operation));
  }
}
