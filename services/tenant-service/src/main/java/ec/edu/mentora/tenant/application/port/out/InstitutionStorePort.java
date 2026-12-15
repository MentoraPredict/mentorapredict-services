package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Where the institution, its modules and the history of its changes are kept. */
public interface InstitutionStorePort {

  /** The identifier of the installed institution, or empty when none was installed yet. */
  Optional<UUID> installedId();

  /** Stores the institution and its modules for the first time. */
  void install(Institution institution, List<InstitutionModule> modules);

  Optional<Institution> find(UUID institutionId);

  List<InstitutionModule> modules(UUID institutionId);

  /**
   * Replaces the data of the institution and adds one history entry per changed field, all or
   * nothing.
   */
  void correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at);
}
