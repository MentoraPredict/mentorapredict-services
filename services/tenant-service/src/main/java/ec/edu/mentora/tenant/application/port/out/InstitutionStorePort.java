package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.FieldChange;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import ec.edu.mentora.tenant.domain.institution.ModuleRules;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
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
   * nothing. With the institution and its modules locked, first checks that the funding of the
   * correction allows the modules that are on, so a change of modules made at the same time cannot
   * slip past the rule.
   *
   * @return true when it was saved; false, with nothing saved, when the funding does not allow a
   *     module that is on
   */
  boolean correct(
      Institution corrected, List<FieldChange> changes, @Nullable UUID authorId, Instant at);

  /**
   * Asks {@link ModuleRules} whether the module can change, with the modules and the funding locked
   * so that two requests cannot break a rule together. When it can, and the module is not already
   * as asked, saves the change, one history entry and the event for the outbox, all or nothing.
   *
   * @return the answer of the rules; the module changed only when it is allowed
   */
  Verdict switchModule(UUID institutionId, ModuleChange change);
}
