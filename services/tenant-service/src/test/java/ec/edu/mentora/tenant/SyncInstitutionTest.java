package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.institution.SyncInstitution;
import ec.edu.mentora.tenant.application.institution.SyncInstitution.InitialName;
import ec.edu.mentora.tenant.application.port.out.InstallationSourcePort;
import ec.edu.mentora.tenant.application.port.out.InstitutionStatePort;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SyncInstitutionTest {
  private final UUID id = UUID.randomUUID();
  private final FakeInstitutionStore store = new FakeInstitutionStore();
  private final Map<UUID, InstitutionStatus> published = new HashMap<>();
  private Optional<UUID> announced = Optional.empty();
  private final InstallationSourcePort source = () -> announced;
  private final InstitutionStatePort state = published::put;
  private final SyncInstitution sync =
      new SyncInstitution(store, source, state, new InitialName("Institución sin nombre"));

  @Test
  void waitsWhileIdentityHasNotPublishedTheInstallation() {
    assertThatThrownBy(sync::execute).isInstanceOf(ServiceUnavailableException.class);

    assertThat(store.installedId()).isEmpty();
    assertThat(published).isEmpty();
  }

  @Test
  void installsTheInstitutionWithItsModulesAndPublishesItAsActive() {
    announced = Optional.of(id);

    sync.execute();

    assertThat(store.find(id)).isPresent();
    assertThat(store.find(id).orElseThrow().profile().name()).isEqualTo("Institución sin nombre");
    assertThat(store.find(id).orElseThrow().profile().amie()).isNull();
    assertThat(store.modules(id)).containsExactlyElementsOf(ModuleCatalogue.initial());
    assertThat(store.modules(id))
        .filteredOn(module -> !module.enabled())
        .extracting(InstitutionModule::code)
        .containsExactly(ModuleCatalogue.PENSIONS);
    assertThat(published).containsEntry(id, InstitutionStatus.ACTIVE);
  }

  @Test
  void repeatingItKeepsTheInstitutionAndPublishesAgainEvenWithoutTheAnnouncement() {
    announced = Optional.of(id);
    sync.execute();
    published.clear();
    announced = Optional.empty();

    sync.execute();

    assertThat(published).containsEntry(id, InstitutionStatus.ACTIVE);
  }

  @Test
  void refusesToPublishWhenTheDatabaseBelongsToAnotherInstallation() {
    announced = Optional.of(id);
    sync.execute();
    published.clear();
    announced = Optional.of(UUID.randomUUID());

    assertThatThrownBy(sync::execute).isInstanceOf(IllegalStateException.class);

    assertThat(published).isEmpty();
  }
}
