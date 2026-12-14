package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class OutboxCompartidoTransaccionIT {
  @Container
  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

  private static OutboxCompartidoPrueba fixture;

  @BeforeAll
  static void setup() {
    fixture = new OutboxCompartidoPrueba(POSTGRES);
  }

  @Test
  void rawDataSourceRollsBackBothWrites() {
    UUID id = UUID.randomUUID();
    assertThatThrownBy(() -> fixture.rollback(id, false))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("synthetic rollback");
    assertThat(fixture.businessCount(id)).isZero();
    assertThat(fixture.outboxCount(id)).isZero();
  }

  @Test
  void transactionAwareProxyRollsBackBothWrites() {
    UUID id = UUID.randomUUID();
    assertThatThrownBy(() -> fixture.rollback(id, true))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("synthetic rollback");
    assertThat(fixture.businessCount(id)).isZero();
    assertThat(fixture.outboxCount(id)).isZero();
  }

  @Test
  void commitPersistsBothWithPlainAndProxyDataSources() {
    for (boolean proxy : new boolean[] {false, true}) {
      UUID id = UUID.randomUUID();
      fixture.commit(id, proxy);
      assertThat(fixture.businessCount(id)).isEqualTo(1);
      assertThat(fixture.outboxCount(id)).isEqualTo(1);
    }
  }

  @Test
  void duplicateEventRollsBackBusinessAndRetainsExistingEvent() {
    for (boolean proxy : new boolean[] {false, true}) {
      UUID id = UUID.randomUUID();
      assertThatThrownBy(() -> fixture.falloOutbox(id, proxy))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("Could not append the outbox message");
      assertThat(fixture.businessCount(id)).isZero();
      assertThat(fixture.outboxCount(id)).isEqualTo(1);
    }
  }

  @Test
  void appendOutsideTransactionRemainsSupported() {
    for (boolean proxy : new boolean[] {false, true}) {
      UUID id = UUID.randomUUID();
      fixture.appendSinTransaccion(id, proxy);
      assertThat(fixture.outboxCount(id)).isEqualTo(1);
    }
  }
}
