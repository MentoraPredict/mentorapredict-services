package ec.edu.mentora.idn.application.installation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ReadInstallationTest {
  private final UUID institution = UUID.randomUUID();
  private final AtomicInteger reads = new AtomicInteger();

  @Test
  void theIdentifierIsReadOnceAndKept() {
    ReadInstallation installation =
        new ReadInstallation(
            () -> {
              reads.incrementAndGet();
              return institution;
            });

    assertThat(installation.institutionId()).isEqualTo(institution);
    assertThat(installation.institutionId()).isEqualTo(institution);
    assertThat(reads).hasValue(1);
  }

  @Test
  void aFailedReadIsTriedAgain() {
    ReadInstallation installation =
        new ReadInstallation(
            () -> {
              if (reads.incrementAndGet() == 1) {
                throw new ServiceUnavailableException("down");
              }
              return institution;
            });

    assertThatThrownBy(installation::institutionId).isInstanceOf(ServiceUnavailableException.class);
    assertThat(installation.institutionId()).isEqualTo(institution);
  }
}
