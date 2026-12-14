package ec.edu.mentora.attendance.application.port.out;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface AuditPort {
  void record(AuditEntry entry);

  record AuditEntry(
      UUID tenantId,
      UUID actorId,
      @Nullable UUID justificationId,
      String action,
      Instant occurredAt,
      Map<String, Object> details) {
    public AuditEntry {
      details = java.util.Collections.unmodifiableMap(new java.util.HashMap<>(details));
    }

    @Override
    public Map<String, Object> details() {
      return java.util.Collections.unmodifiableMap(new java.util.HashMap<>(details));
    }
  }
}
