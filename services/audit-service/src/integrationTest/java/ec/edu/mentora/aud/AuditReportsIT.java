package ec.edu.mentora.aud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.in.BreachUseCase;
import ec.edu.mentora.aud.application.port.in.BreachUseCase.NewBreach;
import ec.edu.mentora.aud.application.port.in.IngestionUseCase;
import ec.edu.mentora.aud.application.port.in.IngestionUseCase.IngestResult;
import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.breach.AffectedResource;
import ec.edu.mentora.aud.domain.breach.BreachReport;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import ec.edu.mentora.aud.domain.report.ResourceAccess;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

/** The access report, the breaches and the support alert on real PostgreSQL. */
@SpringBootTest
@ActiveProfiles("dev")
@ContextConfiguration(initializers = AuditPostgresInitializer.class)
@TestPropertySource(
    properties = {
      "mentora.audit.anomalies.gap-grace=1ms",
      "mentora.audit.anomalies.min-access-count=5"
    })
class AuditReportsIT {
  @Autowired private IngestionUseCase ingestion;
  @Autowired private QueryRecordsUseCase queries;
  @Autowired private BreachUseCase breaches;
  @Autowired private AnomalyUseCase anomalies;

  private final UUID tenant = UUID.randomUUID();
  private final UUID caller = UUID.randomUUID();
  private final Instant start = Instant.now().minus(1, ChronoUnit.HOURS);

  @Test
  void theAccessReportTellsTheRoleHeldAtTheTimeAndNeverWho() {
    UUID teacher = UUID.randomUUID();
    UUID student = UUID.randomUUID();
    roleChange(teacher, null, "DOC", start);
    read(teacher, student, 1, start.plusSeconds(60), Map.of());
    roleChange(teacher, "DOC", "COO", start.plusSeconds(120));
    read(teacher, student, 2, start.plusSeconds(180), Map.of());
    read(teacher, student, 3, start.plusSeconds(240), Map.of("actorRoles", List.of("DIR")));

    List<ResourceAccess> report =
        as(() -> queries.accessReport(caller, "STUDENT", student, 10, null)).items();

    assertThat(report)
        .extracting(ResourceAccess::roles)
        .containsExactly(List.of("DIR"), List.of("COO"), List.of("DOC"));
  }

  @Test
  void aBreachKeepsTheDataReachedInItsPeriod() {
    UUID intruder = UUID.randomUUID();
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    read(intruder, first, 1, start.plusSeconds(10), Map.of());
    read(intruder, first, 2, start.plusSeconds(20), Map.of());
    read(UUID.randomUUID(), second, 3, start.plusSeconds(30), Map.of());
    read(intruder, UUID.randomUUID(), 4, start.minusSeconds(30), Map.of());

    BreachReport registered = register(null, null);
    BreachReport ofIntruder = register(intruder, "STUDENT");

    assertThat(registered.affected())
        .extracting(AffectedResource::resourceId)
        .containsExactlyInAnyOrder(first, second);
    assertThat(ofIntruder.affected()).containsExactly(new AffectedResource("STUDENT", first));
    assertThat(registered.breach().noticeDeadline())
        .isEqualTo(registered.breach().knownAt().plus(24, ChronoUnit.HOURS));
    assertThat(as(() -> breaches.list(caller, 1, null)).nextCursor()).isNotNull();
    assertThat(as(() -> breaches.read(caller, registered.breach().id())))
        .hasValueSatisfying(kept -> assertThat(kept.affected()).hasSize(2));
    assertThat(
            TenantScope.enTenant(
                UUID.randomUUID(), () -> breaches.read(caller, registered.breach().id())))
        .isEmpty();
  }

  private BreachReport register(UUID actor, String resourceType) {
    NewBreach breach =
        new NewBreach(
            start, "Cuenta comprometida", start, start.plusSeconds(60), actor, resourceType);
    return as(() -> breaches.register(caller, breach));
  }

  @Test
  void aBreachOfAnEmptyPeriodAffectsNothingAndAnImpossibleOneIsRefused() {
    BreachReport empty =
        as(
            () ->
                breaches.register(
                    caller,
                    new NewBreach(start, "Sin accesos", start, start.plusSeconds(1), null, null)));

    assertThat(empty.affected()).isEmpty();
    assertThatThrownBy(
            () ->
                as(
                    () ->
                        breaches.register(
                            caller, new NewBreach(start, "Al revés", start, start, null, null))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void anAccessForSupportRaisesOneAlertForThePersonAndTheDay() {
    UUID support = UUID.randomUUID();
    Map<String, Object> details = Map.of("supportAccess", true);

    read(support, UUID.randomUUID(), 1, start, details);
    read(support, UUID.randomUUID(), 2, start, details);

    assertThat(as(() -> anomalies.list(AnomalyType.SUPPORT_ACCESS, 10, null)).items())
        .singleElement()
        .satisfies(alert -> assertThat(alert.actorId()).isEqualTo(support));
  }

  @Test
  void anEditedCustomRoleIsRecordedPermissionByPermission() {
    UUID role = UUID.randomUUID();

    IngestResult result =
        ingestion.ingest(
            new BusinessEvent(
                UUID.randomUUID(),
                "EVT-IDN-PermisosModificados",
                "urn:mentora:identity-service",
                tenant,
                start,
                caller,
                Map.of(
                    "role", "CUSTOM:" + role,
                    "before", "aud.log.read,idn.account.read",
                    "after", "idn.account.read,idn.account.update")));

    assertThat(result).isEqualTo(IngestResult.STORED);
    assertThat(
            as(() ->
                    queries.list(
                        caller,
                        new RecordFilter(null, "ROLE_DEFINITION", role, null, null, null, null),
                        10,
                        null))
                .items())
        .singleElement()
        .satisfies(
            record ->
                assertThat(record.entry().changes())
                    .extracting(FieldChange::field)
                    .containsExactly("permission:aud.log.read", "permission:idn.account.update"));
  }

  private void roleChange(UUID account, String before, String after, Instant at) {
    Map<String, Object> data = new java.util.HashMap<>();
    data.put("personId", UUID.randomUUID().toString());
    data.put("accountId", account.toString());
    data.put("role", after);
    data.put("after", after);
    if (before != null) {
      data.put("before", before);
    }
    ingestion.ingest(
        new BusinessEvent(
            UUID.randomUUID(),
            "EVT-IDN-PermisosModificados",
            "urn:mentora:identity-service",
            tenant,
            at,
            caller,
            data));
  }

  @SuppressWarnings("checkstyle:ParameterNumber") // A test fixture that names what varies.
  private void read(
      UUID actor, UUID student, long sequence, Instant at, Map<String, Object> details) {
    ingestion.ingest(
        new AuditEntry(
            tenant,
            UUID.randomUUID(),
            RecordKind.ACCESS,
            RecordOrigin.REPORTED,
            "people-service",
            sequence,
            ActorType.USER,
            actor,
            "STUDENT",
            student,
            "READ_PROFILE",
            RecordResult.ALLOWED,
            at,
            List.of(),
            details,
            1));
  }

  private <T> T as(Supplier<T> operation) {
    return TenantScope.enTenant(tenant, operation);
  }
}
