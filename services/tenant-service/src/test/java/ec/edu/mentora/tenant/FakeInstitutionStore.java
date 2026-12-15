package ec.edu.mentora.tenant;

import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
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

  @Override
  public Optional<UUID> installedId() {
    return Optional.ofNullable(institution).map(Institution::id);
  }

  @Override
  public void install(Institution toInstall, List<InstitutionModule> installedModules) {
    institution = toInstall;
    modules = List.copyOf(installedModules);
  }

  @Override
  public Optional<Institution> find(UUID institutionId) {
    return Optional.ofNullable(institution).filter(found -> found.id().equals(institutionId));
  }

  @Override
  public List<InstitutionModule> modules(UUID institutionId) {
    return modules;
  }

  @Override
  public void correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at) {
    institution = corrected;
    changes.forEach(change -> history.add(new Entry(corrected.id(), authorId, change)));
  }

  /** Turns a module on or off without going through the use cases that do not exist yet. */
  public void setModules(List<InstitutionModule> replacement) {
    modules = List.copyOf(replacement);
  }

  public List<Entry> history() {
    return List.copyOf(history);
  }
}
