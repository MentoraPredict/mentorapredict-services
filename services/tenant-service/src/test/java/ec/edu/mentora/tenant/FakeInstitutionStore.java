package ec.edu.mentora.tenant;

import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.CorrectionVerdict;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import ec.edu.mentora.tenant.domain.institution.ModuleRules;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.SchoolCalendar;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriodsRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The store in memory, for the tests that do not need a database. */
public final class FakeInstitutionStore implements InstitutionStorePort {
  /** One history entry that was written. */
  public record Entry(UUID institutionId, @Nullable UUID authorId, FieldChange change) {}

  private @Nullable Institution institution;
  private @Nullable String logo;
  private List<InstitutionModule> modules = List.of();
  private final List<Entry> history = new ArrayList<>();
  private final List<ModuleSwitched> switched = new ArrayList<>();
  private final List<InstitutionRegistered> registered = new ArrayList<>();
  private @Nullable ParameterHistory periods;

  @Override
  public Optional<UUID> installedId() {
    return Optional.ofNullable(institution).map(Institution::id);
  }

  @Override
  public void install(Institution toInstall, List<InstitutionModule> installedModules) {
    institution = toInstall;
    modules = List.copyOf(installedModules);
    history.clear();
    switched.clear();
    registered.clear();
    periods = null;
    logo = null;
  }

  @Override
  public Optional<Institution> find(UUID institutionId) {
    return Optional.ofNullable(institution).filter(found -> found.id().equals(institutionId));
  }

  @Override
  public List<InstitutionModule> modules(UUID institutionId) {
    return List.copyOf(modules);
  }

  @Override
  public Optional<String> logo(UUID institutionId) {
    return Optional.ofNullable(logo);
  }

  @Override
  public void replaceLogo(
      UUID institutionId, @Nullable String next, @Nullable UUID authorId, Instant at) {
    if (!Objects.equals(logo, next)) {
      logo = next;
      history.add(new Entry(institutionId, authorId, new FieldChange("logo", null, null)));
    }
  }

  @Override
  public CorrectionVerdict correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at) {
    Classification classification = corrected.profile().classification();
    if (ModuleCatalogue.conflictsWithFunding(modules, classification.funding())) {
      return CorrectionVerdict.FUNDING_CONFLICTS_WITH_MODULE;
    }
    ParameterHistory known = periods;
    if (known != null
        && GradingPeriodsRules.contradicts(classification, known, SchoolCalendar.dayOf(at))) {
      return CorrectionVerdict.CLASSIFICATION_CONFLICTS_WITH_PERIODS;
    }
    changes.forEach(change -> history.add(new Entry(corrected.id(), authorId, change)));
    Institution before = institution;
    if (corrected.profile().complete() && before != null && before.registeredAt() == null) {
      institution = corrected.registeredAt(at);
      registered.add(
          new InstitutionRegistered(
              UUID.randomUUID(),
              Objects.requireNonNull(corrected.profile().amie()),
              corrected.profile().name(),
              modules.stream()
                  .filter(InstitutionModule::contracted)
                  .map(InstitutionModule::code)
                  .toList(),
              SchoolCalendar.dayOf(at),
              at));
      return CorrectionVerdict.SAVED_AND_REGISTERED;
    }
    institution = corrected;
    return CorrectionVerdict.SAVED;
  }

  @Override
  public Verdict switchModule(UUID institutionId, ModuleChange change) {
    String code = change.code();
    boolean enabled = change.enabled();
    UUID authorId = change.authorId();
    Institution current = find(institutionId).orElseThrow();
    Verdict verdict =
        ModuleRules.check(modules, current.profile().classification().funding(), code, enabled);
    boolean differs =
        modules.stream()
            .anyMatch(module -> module.code().equals(code) && module.enabled() != enabled);
    if (verdict.allowed() && differs) {
      modules =
          modules.stream()
              .map(
                  module ->
                      module.code().equals(code)
                          ? new InstitutionModule(code, module.contracted(), enabled)
                          : module)
              .toList();
      history.add(
          new Entry(
              institutionId,
              authorId,
              new FieldChange(code, String.valueOf(!enabled), String.valueOf(enabled))));
      switched.add(new ModuleSwitched(UUID.randomUUID(), code, enabled, change.at()));
    }
    return verdict;
  }

  /** The grading periods that a correction of the classification has to respect. */
  public void setPeriods(ParameterHistory history) {
    periods = history;
  }

  /** Replaces the modules, to start a test from a state the use cases cannot reach. */
  public void setModules(List<InstitutionModule> replacement) {
    modules = List.copyOf(replacement);
  }

  public List<Entry> history() {
    return List.copyOf(history);
  }

  /** The module events that the outbox would hold, oldest first. */
  public List<ModuleSwitched> switched() {
    return List.copyOf(switched);
  }

  /** The registration events that the outbox would hold: none, or one. */
  public List<InstitutionRegistered> registered() {
    return List.copyOf(registered);
  }
}
