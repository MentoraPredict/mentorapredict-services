package ec.edu.mentora.platform.outbox;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class OutboxJdbcTransactionTest {
  @Test
  void appendUsesTheTransactionConnectionUntilCommit() throws Exception {
    DataSource source = mock(DataSource.class);
    Connection connection = mock(Connection.class);
    when(source.getConnection()).thenReturn(connection);
    when(connection.getAutoCommit()).thenReturn(true);
    try (PreparedStatement statement = mock(PreparedStatement.class)) {
      when(connection.prepareStatement(anyString())).thenReturn(statement);
      TransactionTemplate transaction =
          new TransactionTemplate(new DataSourceTransactionManager(source));
      transaction.executeWithoutResult(
          ignored -> {
            new OutboxJdbc(source)
                .append(
                    new OutboxMessage(UUID.randomUUID(), "mp.b.persona.v1", "{}", Instant.EPOCH));
            long acquisitions =
                mockingDetails(source).getInvocations().stream()
                    .filter(call -> call.getMethod().getName().equals("getConnection"))
                    .count();
            org.assertj.core.api.Assertions.assertThat(acquisitions).isEqualTo(1);
            try {
              verify(connection, never()).close();
            } catch (java.sql.SQLException error) {
              throw new AssertionError(error);
            }
          });
    }

    verify(connection).commit();
    verify(connection).close();
  }
}
