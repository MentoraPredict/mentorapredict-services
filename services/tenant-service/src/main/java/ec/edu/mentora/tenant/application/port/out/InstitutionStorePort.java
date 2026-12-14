package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.CorrectionVerdict;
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

  /** The logo, or empty when the institution has none. */
  Optional<String> logo(UUID institutionId);

  /**
   * Keeps or, when it is null, removes the logo, with its history entry, which never holds the
   * image. Nothing changes and nothing is written when it is the one there already was.
   */
  void replaceLogo(UUID institutionId, @Nullable String logo, @Nullable UUID authorId, Instant at);

  /**
   * Replaces the data of the institution and adds one history entry per changed field, all or
   * nothing. With the institution, its modules and its grading periods locked, first checks that
   * the funding of the correction allows the modules that are on and that the classification does
   * not contradict the periods in force or scheduled, so a change made at the same time cannot slip
   * past the rules.
   *
   * <p>When the corrected data is complete and the institution was not registered, it also marks
   * the registration and writes {@code InstitutionRegistered} in the outbox, in the same
   * transaction. The mark is set under the lock, so two corrections at the same time register it
   * once.
   *
   * @return {@link CorrectionVerdict#SAVED}, or {@link CorrectionVerdict#SAVED_AND_REGISTERED} when
   *     it also registered the institution; otherwise what is in conflict, with nothing saved
   */
  CorrectionVerdict correct(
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
