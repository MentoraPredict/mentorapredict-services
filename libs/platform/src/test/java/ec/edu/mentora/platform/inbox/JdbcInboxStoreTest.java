package ec.edu.mentora.platform.inbox;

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
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@SuppressFBWarnings(
    value = {"OBL", "ODR"},
    justification = "Stubbing and verifying a mock opens no statement or result set.")
class JdbcInboxStoreTest {

  private static final UUID ID = UUID.fromString("018f0000-0000-7000-8000-000000000002");

  private final DataSource dataSource = mock(DataSource.class);
  private final Connection connection = mock(Connection.class);
  private final PreparedStatement statement = mock(PreparedStatement.class);
  private final InboxStore store = new JdbcInboxStore(dataSource);

  @BeforeEach
  void connect() throws SQLException {
    when(dataSource.getConnection()).thenReturn(connection);
    when(connection.prepareStatement(anyString())).thenReturn(statement);
  }

  @Test
  void marksAMessageOnlyTheFirstTime() throws SQLException {
    when(statement.executeUpdate()).thenReturn(1, 0);

    assertThat(store.tryMarkProcessed(ID)).isTrue();
    assertThat(store.tryMarkProcessed(ID)).isFalse();
    verify(connection, org.mockito.Mockito.times(2))
        .prepareStatement(contains("ON CONFLICT (message_id) DO NOTHING"));
    verify(statement, org.mockito.Mockito.times(2)).setObject(1, ID);
  }

  @Test
  void tellsWhetherAMessageWasProcessed() throws SQLException {
    ResultSet rows = mock(ResultSet.class);
    when(statement.executeQuery()).thenReturn(rows);
    when(rows.next()).thenReturn(true, false);

    assertThat(store.isProcessed(ID)).isTrue();
    assertThat(store.isProcessed(ID)).isFalse();
  }

  @Test
  void reportsWhichOperationFailed() throws SQLException {
    SQLException failure = new SQLException("down");
    when(dataSource.getConnection()).thenThrow(failure);

    assertThatThrownBy(() -> store.tryMarkProcessed(ID))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Could not mark the inbox message as processed")
        .hasCause(failure);
    assertThatThrownBy(() -> store.isProcessed(ID))
        .hasMessage("Could not read the inbox message")
        .hasCause(failure);
  }
}
