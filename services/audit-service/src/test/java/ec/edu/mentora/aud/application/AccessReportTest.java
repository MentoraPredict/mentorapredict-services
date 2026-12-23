package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.record.AuditQueries;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.integrity.ChainBreak;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import ec.edu.mentora.aud.domain.report.ResourceAccess;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** Who accessed a resource, told by the roles held at the moment of each access. */
class AccessReportTest {
  private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");

  private final UUID tenant = UUID.randomUUID();
  private final UUID actor = UUID.randomUUID();
  private final Trail trail = new Trail();
  private final AuditQueries queries = new AuditQueries(trail, UUID::randomUUID, Fakes.clock());

  private Page<ResourceAccess> report() {
    return TenantScope.enTenant(
        tenant,
        () -> queries.accessReport(UUID.randomUUID(), "STUDENT", UUID.randomUUID(), 10, null));
  }

  @SuppressWarnings("checkstyle:ParameterNumber") // A test fixture that names what varies.
  private AuditEntry entry(
      RecordKind kind,
      ActorType actorType,
      @Nullable UUID by,
      int day,
      List<FieldChange> changes,
      Map<String, Object> details) {
    return new AuditEntry(
        tenant,
        UUID.randomUUID(),
        kind,
        RecordOrigin.DERIVED,
        "identity-service",
        null,
        actorType,
        by,
        "STUDENT",
        UUID.randomUUID(),
        "READ_PROFILE",
        RecordResult.ALLOWED,
        START.plusSeconds(86_400L * day),
        changes,
        details,
        1);
  }

  private static FieldChange role(@Nullable String before, @Nullable String after) {
    return new FieldChange("role", null, null, before, after);
  }

  private AuditEntry access(ActorType type, @Nullable UUID by, int day) {
    return entry(RecordKind.ACCESS, type, by, day, List.of(), Map.of());
  }

  private AuditEntry roleChange(int day, FieldChange... changes) {
    return entry(RecordKind.CHANGE, ActorType.USER, actor, day, List.of(changes), Map.of());
  }

  @Test
  void usesTheRolesTheProducerReported() {
    trail.accesses.add(
        entry(
            RecordKind.ACCESS,
            ActorType.USER,
            actor,
            1,
            List.of(),
            Map.of("actorRoles", List.of("TEACHER", 3))));

    assertThat(report().items())
        .singleElement()
        .satisfies(found -> assertThat(found.roles()).containsExactly("TEACHER"));
    assertThat(trail.roleQueries).isZero();
  }

  @Test
  void rebuildsTheRolesHeldAtTheMomentOfEachAccess() {
    trail.accesses.add(access(ActorType.USER, actor, 3));
    trail.accesses.add(access(ActorType.USER, actor, 6));
    // Given newest first and in two pages, as the store does.
    trail.rolePages.add(
        List.of(
            roleChange(9, role(null, "ADMIN")),
            roleChange(
                5,
                role("TEACHER", null),
                role(null, "COUNSELOR"),
                new FieldChange("name", null, null, "a", "b"))));
    trail.rolePages.add(List.of(roleChange(1, role(null, "TEACHER"))));

    List<ResourceAccess> found = report().items();

    assertThat(found.get(0).roles()).containsExactly("TEACHER");
    assertThat(found.get(1).roles()).containsExactly("COUNSELOR");
    // The history of an account is read once, page by page, for the whole report.
    assertThat(trail.roleQueries).isEqualTo(2);
  }

  @Test
  void theSystemAndAServiceHaveNoRoles() {
    trail.accesses.add(access(ActorType.SYSTEM, null, 1));
    trail.accesses.add(access(ActorType.SERVICE, actor, 1));

    assertThat(report().items()).allSatisfy(found -> assertThat(found.roles()).isEmpty());
    assertThat(trail.roleQueries).isZero();
  }

  /** Answers the accesses of the report and the role changes, the second page by page. */
  @SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
  private static final class Trail implements AuditRecordStore {
    final List<AuditEntry> accesses = new ArrayList<>();
    final List<List<AuditEntry>> rolePages = new ArrayList<>();
    int roleQueries;

    @Override
    public boolean append(AuditEntry entry) {
      return true;
    }

    @Override
    public Page<AuditRecord> list(RecordFilter filter, int limit, @Nullable String cursor) {
      if (filter.kind() == RecordKind.ACCESS) {
        return new Page<>(records(accesses), "more");
      }
      int page = cursor == null ? 0 : Integer.parseInt(cursor);
      roleQueries++;
      if (rolePages.isEmpty()) {
        return new Page<>(List.of(), null);
      }
      String next = page + 1 < rolePages.size() ? Integer.toString(page + 1) : null;
      return new Page<>(records(rolePages.get(page)), next);
    }

    private static List<AuditRecord> records(List<AuditEntry> entries) {
      return entries.stream()
          .map(entry -> new AuditRecord(entry, 1, entry.occurredAt(), "", ""))
          .toList();
    }

    @Override
    public Optional<AuditRecord> find(UUID recordId) {
      return Optional.empty();
    }

    @Override
    public Optional<ChainBreak> firstBreak(long fromNumber) {
      return Optional.empty();
    }

    @Override
    public long lastNumber() {
      return 0;
    }

    @Override
    public Optional<String> hashOf(long number) {
      return Optional.empty();
    }
  }
}
