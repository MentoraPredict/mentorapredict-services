package ec.edu.mentora.aud.application.record;

import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.report.ResourceAccess;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Who accessed a resource, told by role. The roles are the ones the producer put in the record;
 * when it put none, they are rebuilt from the role changes the trail holds for that account, up to
 * the moment of the access. One instance serves one report.
 */
final class AccessReport {
  private static final int PAGE = 200;

  private final AuditRecordStore records;
  private final Map<UUID, List<AuditEntry>> roleChanges = new HashMap<>();

  AccessReport(AuditRecordStore records) {
    this.records = records;
  }

  Page<ResourceAccess> of(
      String resourceType, UUID resourceId, int limit, @Nullable String cursor) {
    RecordFilter filter =
        new RecordFilter(null, resourceType, resourceId, RecordKind.ACCESS, null, null, null);
    Page<AuditRecord> page = records.list(filter, limit, cursor);
    List<ResourceAccess> accesses = page.items().stream().map(this::access).toList();
    return new Page<>(accesses, page.nextCursor());
  }

  private ResourceAccess access(AuditRecord record) {
    AuditEntry entry = record.entry();
    return new ResourceAccess(entry.occurredAt(), roles(entry), entry.purpose(), entry.result());
  }

  private List<String> roles(AuditEntry entry) {
    if (entry.details().get("actorRoles") instanceof List<?> reported && !reported.isEmpty()) {
      return reported.stream().filter(String.class::isInstance).map(String.class::cast).toList();
    }
    UUID actor = entry.actorId();
    if (actor == null || entry.actorType() != ActorType.USER) {
      return List.of();
    }
    return rolesAt(actor, entry.occurredAt());
  }

  private List<String> rolesAt(UUID actor, Instant moment) {
    Set<String> held = new LinkedHashSet<>();
    for (AuditEntry change : roleChanges.computeIfAbsent(actor, this::changesOf)) {
      if (change.occurredAt().isAfter(moment)) {
        break;
      }
      for (FieldChange field : change.changes()) {
        if ("role".equals(field.field())) {
          apply(held, field);
        }
      }
    }
    return List.copyOf(held);
  }

  private static void apply(Set<String> held, FieldChange change) {
    String before = change.before();
    String after = change.after();
    if (before != null) {
      held.remove(before);
    }
    if (after != null) {
      held.add(after);
    }
  }

  /** The changes of the roles of an account, oldest first. */
  private List<AuditEntry> changesOf(UUID account) {
    RecordFilter filter =
        new RecordFilter(null, "USER_PERMISSIONS", account, RecordKind.CHANGE, null, null, null);
    List<AuditEntry> changes = new ArrayList<>();
    String cursor = null;
    do {
      Page<AuditRecord> page = records.list(filter, PAGE, cursor);
      page.items().forEach(record -> changes.add(record.entry()));
      cursor = page.nextCursor();
    } while (cursor != null);
    changes.sort(Comparator.comparing(AuditEntry::occurredAt));
    return changes;
  }
}
