package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.tenant.application.port.out.ParameterStorePort;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.institution.ParameterChanged;
import ec.edu.mentora.tenant.domain.parameter.Archival;
import ec.edu.mentora.tenant.domain.parameter.ArchivedVersion;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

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
            announce(institutionId, archivedChange(history, target, archival));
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
            announce(institutionId, addedChange(history, version));
          }
          return verdict;
        });
  }

  /** What the added version replaces from its first day, as the history was before it. */
  private static ParameterChanged addedChange(ParameterHistory before, ParameterVersion version) {
    return new ParameterChanged(
        UUID.randomUUID(),
        version.code().name(),
        ParameterChanged.Change.VERSION_ADDED,
        version.validFrom(),
        valueOn(before, version.validFrom()),
        ParameterRows.json(version.value()),
        version.authorId(),
        version.createdAt());
  }

  /** What applies again on the day of a version once it no longer counts. */
  private static ParameterChanged archivedChange(
      ParameterHistory before, ParameterVersion archived, Archival archival) {
    ParameterHistory after =
        new ParameterHistory(
            before.code(),
            before.all().stream()
                .map(ParameterHistory.Dated::version)
                .filter(version -> !version.validFrom().equals(archived.validFrom()))
                .toList());
    return new ParameterChanged(
        UUID.randomUUID(),
        archived.code().name(),
        ParameterChanged.Change.VERSION_ARCHIVED,
        archived.validFrom(),
        ParameterRows.json(archived.value()),
        valueOn(after, archived.validFrom()),
        archival.authorId(),
        archival.at());
  }

  private static @Nullable String valueOn(ParameterHistory history, LocalDate day) {
    return history.at(day).map(dated -> ParameterRows.json(dated.version().value())).orElse(null);
  }

  /** Written in the transaction of the change, so neither exists without the other. */
  private void announce(UUID institutionId, ParameterChanged event) {
    db.jdbc()
        .update(
            "insert into ten.event_outbox (tenant_id, event_id, event_type, payload, occurred_at)"
                + " values (?, ?, ?, ?::jsonb, ?)",
            institutionId,
            event.eventId(),
            ParameterPayload.TYPE,
            ParameterPayload.of(event).write(),
            Timestamp.from(event.occurredAt()));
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
