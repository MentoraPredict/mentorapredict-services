package ec.edu.mentora.platform.audit;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DataSourceUtils;

/**
 * The sequence in a table of the service. It takes part in the current transaction, so a read that
 * is rolled back leaves no hole in the numbers.
 */
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class JdbcProducerSequence implements ProducerSequence {

  private static final String NEXT =
      "INSERT INTO audit_producer_sequence (tenant_id, value) VALUES (?, 1) "
          + "ON CONFLICT (tenant_id) DO UPDATE SET value = audit_producer_sequence.value + 1 "
          + "RETURNING value";

  private final DataSource dataSource;

  public JdbcProducerSequence(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  @Override
  public long next(UUID tenantId) {
    try {
      Connection connection = DataSourceUtils.doGetConnection(dataSource);
      try (var statement = connection.prepareStatement(NEXT)) {
        statement.setObject(1, tenantId);
        try (var result = statement.executeQuery()) {
          if (!result.next()) {
            throw new IllegalStateException("The sequence returned no number");
          }
          return result.getLong(1);
        }
      } finally {
        DataSourceUtils.releaseConnection(connection, dataSource);
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("Could not number the audit record", exception);
    }
  }
}
