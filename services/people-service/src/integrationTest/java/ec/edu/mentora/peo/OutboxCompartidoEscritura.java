package ec.edu.mentora.peo;

import ec.edu.mentora.platform.outbox.JdbcOutboxStore;
import ec.edu.mentora.platform.outbox.OutboxMessage;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** Calls the unchanged shared adapter with either a plain or transaction-aware source. */
final class OutboxCompartidoEscritura {
  private OutboxCompartidoEscritura() {}

  static void append(DataSource source, UUID id, boolean proxy) {
    DataSource selected = proxy ? new TransactionAwareDataSourceProxy(source) : source;
    new JdbcOutboxStore(selected)
        .append(new OutboxMessage(id, "synthetic.topic", "{}", Instant.now()));
  }
}
