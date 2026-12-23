package ec.edu.mentora.platform.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

@SuppressFBWarnings(
    value = {"OBL", "ODR"},
    justification = "Stubbing and verifying a mock opens no statement or result set.")
class JdbcOutboxStoreTest {

  private static final UUID ID = UUID.fromString("018f0000-0000-7000-8000-000000000001");
  private static final Instant OCCURRED_AT = Instant.parse("2026-11-27T10:15:30Z");

  private final DataSource dataSource = mock(DataSource.class);
  private final Connection connection = mock(Connection.class);
  private final PreparedStatement statement = mock(PreparedStatement.class);

  @BeforeEach
  void connect() throws SQLException {
    when(dataSource.getConnection()).thenReturn(connection);
    when(connection.prepareStatement(anyString())).thenReturn(statement);
  }

  @Test
  void appendsTheMessageAndReturnsTheConnection() throws SQLException {
    new JdbcOutboxStore(dataSource)
        .append(new OutboxMessage(ID, "mp.aul.aula.v1", "{}", OCCURRED_AT));

    verify(connection).prepareStatement(contains("INSERT INTO outbox_message"));
    verify(statement).setObject(1, ID);
    verify(statement).setString(2, "mp.aul.aula.v1");
    verify(statement).setString(3, "{}");
    verify(statement).setTimestamp(4, Timestamp.from(OCCURRED_AT));
    verify(statement).executeUpdate();
    verify(connection).close();
  }

  @Test
  void usesTheTargetOfATransactionAwareProxy() throws SQLException {
    new JdbcOutboxStore(new TransactionAwareDataSourceProxy(dataSource)).markPublished(ID);

    verify(connection).prepareStatement(contains("SET published_at"));
    verify(statement).setObject(1, ID);
    verify(statement).executeUpdate();
    verify(connection).close();
  }

  @Test
  void readsThePendingMessagesUpToTheLimit() throws SQLException {
    ResultSet rows = mock(ResultSet.class);
    when(statement.executeQuery()).thenReturn(rows);
    when(rows.next()).thenReturn(true, false);
    when(rows.getObject(1, UUID.class)).thenReturn(ID);
    when(rows.getString(2)).thenReturn("mp.aul.aula.v1");
    when(rows.getString(3)).thenReturn("{}");
    when(rows.getTimestamp(4)).thenReturn(Timestamp.from(OCCURRED_AT));

    OutboxMessage[] pending = new JdbcOutboxStore(dataSource).pending(2);

    verify(statement).setInt(1, 2);
    assertThat(pending)
        .startsWith(new OutboxMessage(ID, "mp.aul.aula.v1", "{}", OCCURRED_AT))
        .hasSize(2);
  }

  @Test
  void reportsWhichOperationFailed() throws SQLException {
    SQLException failure = new SQLException("down");
    when(connection.prepareStatement(anyString())).thenThrow(failure);
    JdbcOutboxStore store = new JdbcOutboxStore(dataSource);

    assertThatThrownBy(() -> store.append(new OutboxMessage(ID, "topic", "{}", OCCURRED_AT)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Could not append the outbox message")
        .hasCause(failure);
    assertThatThrownBy(() -> store.pending(1))
        .hasMessage("Could not read pending outbox messages")
        .hasCause(failure);
    assertThatThrownBy(() -> store.markPublished(ID))
        .hasMessage("Could not mark the outbox message as published")
        .hasCause(failure);
  }
}
