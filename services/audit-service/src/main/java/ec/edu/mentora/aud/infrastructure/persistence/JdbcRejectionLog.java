package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.RejectionLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Counts the messages that were not accepted. It stores the source and the reason only. */
public final class JdbcRejectionLog implements RejectionLog {
  private static final Logger LOG = LoggerFactory.getLogger(JdbcRejectionLog.class);
  private static final int MAX_LENGTH = 200;

  private final TenantJdbc db;

  public JdbcRejectionLog(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public void add(String source, String reason) {
    String cleanSource = shorten(source);
    String cleanReason = shorten(reason);
    LOG.error("An audit message was rejected: source={}, reason={}", cleanSource, cleanReason);
    db.runShared(
        () ->
            db.jdbc()
                .update(
                    "insert into aud.rejected_message (source, reason) values (?, ?)",
                    cleanSource,
                    cleanReason));
  }

  private static String shorten(String text) {
    return text.length() <= MAX_LENGTH ? text : text.substring(0, MAX_LENGTH);
  }
}
