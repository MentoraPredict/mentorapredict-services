package ec.edu.mentora.platform.audit;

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
class JdbcProducerSequenceTest {

  private static final UUID TENANT = UUID.fromString("018f0000-0000-7000-8000-000000000003");

  private final DataSource dataSource = mock(DataSource.class);
  private final Connection connection = mock(Connection.class);
  private final PreparedStatement statement = mock(PreparedStatement.class);
  private final ResultSet result = mock(ResultSet.class);
  private final ProducerSequence sequence = new JdbcProducerSequence(dataSource);

  @BeforeEach
  void connect() throws SQLException {
    when(dataSource.getConnection()).thenReturn(connection);
    when(connection.prepareStatement(anyString())).thenReturn(statement);
    when(statement.executeQuery()).thenReturn(result);
  }

  @Test
  void returnsTheNextNumberOfTheInstitution() throws SQLException {
    when(result.next()).thenReturn(true);
    when(result.getLong(1)).thenReturn(7L);

    assertThat(sequence.next(TENANT)).isEqualTo(7);
    verify(connection).prepareStatement(contains("ON CONFLICT (tenant_id) DO UPDATE"));
    verify(statement).setObject(1, TENANT);
    verify(connection).close();
  }

  @Test
  void failsWhenTheDatabaseReturnsNoNumber() throws SQLException {
    when(result.next()).thenReturn(false);

    assertThatThrownBy(() -> sequence.next(TENANT))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("The sequence returned no number");
  }

  @Test
  void reportsADatabaseFailure() throws SQLException {
    SQLException failure = new SQLException("down");
    when(statement.executeQuery()).thenThrow(failure);

    assertThatThrownBy(() -> sequence.next(TENANT))
        .hasMessage("Could not number the audit record")
        .hasCause(failure);
    verify(connection).close();
  }
}
