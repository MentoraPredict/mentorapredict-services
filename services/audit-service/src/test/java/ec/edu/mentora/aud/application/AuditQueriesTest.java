package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.application.record.AuditQueries;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The audit trail audits its own readers. */
class AuditQueriesTest {
  private final UUID tenant = UUID.randomUUID();
  private final UUID caller = UUID.randomUUID();
  private final Fakes.Records records = new Fakes.Records();
  private final AuditQueries queries = new AuditQueries(records, UUID::randomUUID, Fakes.clock());

  @Test
  void aQueryIsRecordedAsAnAccessByTheCallerBeforeItIsAnswered() {
    TenantScope.enTenant(tenant, () -> queries.list(caller, RecordFilter.none(), 50, null));

    assertThat(records.listed).isTrue();
    assertThat(records.entries)
        .singleElement()
        .satisfies(
            entry -> {
              assertThat(entry.kind()).isEqualTo(RecordKind.ACCESS);
              assertThat(entry.origin()).isEqualTo(RecordOrigin.DERIVED);
              assertThat(entry.producer()).isEqualTo("audit-service");
              assertThat(entry.actorType()).isEqualTo(ActorType.USER);
              assertThat(entry.actorId()).isEqualTo(caller);
              assertThat(entry.tenantId()).isEqualTo(tenant);
              assertThat(entry.resourceType()).isEqualTo("AUDIT_LOG");
              assertThat(entry.purpose()).isEqualTo("AUDIT_QUERY");
            });
  }

  @Test
  void ifTheQueryCannotBeRecordedItIsNotAnswered() {
    records.failure = new ServiceUnavailableException("down");

    assertThatThrownBy(
            () ->
                TenantScope.enTenant(
                    tenant, () -> queries.list(caller, RecordFilter.none(), 50, null)))
        .isInstanceOf(ServiceUnavailableException.class);
    assertThat(records.listed).isFalse();
  }

  @Test
  void readingOneRecordIsRecordedToo() {
    TenantScope.enTenant(tenant, () -> queries.read(caller, UUID.randomUUID()));

    assertThat(records.entries)
        .singleElement()
        .satisfies(entry -> assertThat(entry.purpose()).isEqualTo("AUDIT_RECORD_READ"));
  }
}
