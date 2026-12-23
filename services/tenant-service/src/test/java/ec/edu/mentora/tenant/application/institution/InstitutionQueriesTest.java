package ec.edu.mentora.tenant.application.institution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Reading the installed institution and its logo. */
class InstitutionQueriesTest {
  private final InstitutionStorePort store = mock(InstitutionStorePort.class);
  private final ManageInstitution institution = new ManageInstitution(store, Clock.systemUTC());
  private final UUID id = UUID.randomUUID();

  @Test
  void theInstalledIdentifierIsReadOnceAndKept() {
    ReadInstitutionId read = new ReadInstitutionId(store);
    when(store.installedId()).thenReturn(Optional.empty()).thenReturn(Optional.of(id));

    assertThatThrownBy(read::institutionId).isInstanceOf(ServiceUnavailableException.class);
    assertThat(read.institutionId()).isEqualTo(id);
    assertThat(read.institutionId()).isEqualTo(id);
    verify(store, times(2)).installedId();
  }

  @Test
  void aMissingInstitutionIsReportedAsUnavailable() {
    when(store.find(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> institution.read(id))
        .isInstanceOf(ServiceUnavailableException.class)
        .hasMessage("The institution is not installed");
  }

  @Test
  void anInstitutionWithoutALogoHasNone() {
    when(store.logo(id))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of("https://example.test/a.png"));

    assertThat(institution.logo(id)).isNull();
    assertThat(institution.logo(id)).isEqualTo("https://example.test/a.png");
  }
}
