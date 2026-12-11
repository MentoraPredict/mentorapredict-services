package ec.edu.mentora.tenant;

import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import ec.edu.mentora.tenant.domain.institution.ModuleRules;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The store in memory, for the tests that do not need a database. */
public final class FakeInstitutionStore implements InstitutionStorePort {
  /** One history entry that was written. */
  public record Entry(UUID institutionId, @Nullable UUID authorId, FieldChange change) {}

  private @Nullable Institution institution;
  private List<InstitutionModule> modules = List.of();
  private final List<Entry> history = new ArrayList<>();
  private final List<ModuleSwitched> switched = new ArrayList<>();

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
  public boolean correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at) {
    if (ModuleCatalogue.conflictsWithFunding(
        modules, corrected.profile().classification().funding())) {
      return false;
    }
    institution = corrected;
    changes.forEach(change -> history.add(new Entry(corrected.id(), authorId, change)));
    return true;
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

  /** Replaces the modules, to start a test from a state the use cases cannot reach. */
  public void setModules(List<InstitutionModule> replacement) {
    modules = List.copyOf(replacement);
  }

  public List<Entry> history() {
    return List.copyOf(history);
  }

  /** The events that the outbox would hold, oldest first. */
  public List<ModuleSwitched> switched() {
    return List.copyOf(switched);
  }
}
