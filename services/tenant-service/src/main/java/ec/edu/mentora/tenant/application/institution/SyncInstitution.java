package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.SyncInstitutionUseCase;
import ec.edu.mentora.tenant.application.port.out.InstallationSourcePort;
import ec.edu.mentora.tenant.application.port.out.InstitutionStatePort;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.UUID;

/**
 * Takes the identifier of the installation from identity-service, creates the institution with its
 * modules the first time, and publishes its state for the authorizer. An installation without AMIE
 * or any other data is allowed: the administrator completes it later.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class SyncInstitution implements SyncInstitutionUseCase {
  private final InstitutionStorePort store;
  private final InstallationSourcePort installation;
  private final InstitutionStatePort state;
  private final InitialName initialName;

  /**
   * The name a new institution has until its administrator corrects it.
   *
   * @param value the name
   */
  public record InitialName(String value) {}

  public SyncInstitution(
      InstitutionStorePort store,
      InstallationSourcePort installation,
      InstitutionStatePort state,
      InitialName initialName) {
    this.store = store;
    this.installation = installation;
    this.state = state;
    this.initialName = initialName;
  }

  @Override
  public void execute() {
    Optional<UUID> installed = store.installedId();
    Optional<UUID> announced = installation.installationId();
    if (installed.isPresent()
        && announced.isPresent()
        && !installed.get().equals(announced.get())) {
      // The database belongs to another installation: publishing would give the authorizer an
      // institution that identity-service does not know.
      throw new IllegalStateException(
          "The database holds institution %s but identity-service announces %s"
              .formatted(installed.get(), announced.get()));
    }
    UUID id = installed.orElseGet(() -> install(announced));
    Institution institution =
        store.find(id).orElseThrow(() -> new IllegalStateException("The institution is missing"));
    state.publish(id, institution.status());
  }

  private UUID install(Optional<UUID> announced) {
    UUID id =
        announced.orElseThrow(
            () ->
                new ServiceUnavailableException(
                    "identity-service has not published the installation"));
    store.install(
        new Institution(
            id, InstitutionProfile.named(initialName.value()), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
    return id;
  }
}
