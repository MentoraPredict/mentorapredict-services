package ec.edu.mentora.attendance.infrastructure.outbox;

import ec.edu.mentora.attendance.infrastructure.TenantSql;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Micrometer meters of the attendance transactional outbox.
 *
 * <p>Pending, failed and age values are read from the outbox per tenant because the table uses
 * forced row-level security. The outbox tenant directory itself is not protected, so it lists the
 * institutions whose pending rows must be aggregated.
 */
@Component
class OutboxMetrics {

  static final String PENDING = "mentora.attendance.outbox.pending";
  static final String OLDEST_AGE = "mentora.attendance.outbox.oldest.age";
  static final String FAILED = "mentora.attendance.outbox.failed";
  static final String PUBLISHED = "mentora.attendance.outbox.published";
  static final String ERRORS = "mentora.attendance.outbox.publish.errors";

  private final DSLContext dsl;
  private final Counter published;
  private final Counter errors;

  OutboxMetrics(DSLContext dsl, MeterRegistry registry) {
    this.dsl = dsl;
    this.published =
        Counter.builder(PUBLISHED)
            .description("Attendance outbox events successfully published to Kafka")
            .register(registry);
    this.errors =
        Counter.builder(ERRORS)
            .description("Failed attempts to publish an attendance outbox event")
            .register(registry);
    Gauge.builder(PENDING, this, OutboxMetrics::pending)
        .description("Attendance outbox events waiting to be published")
        .register(registry);
    Gauge.builder(OLDEST_AGE, this, OutboxMetrics::oldestAgeSeconds)
        .description("Age in seconds of the oldest pending attendance outbox event")
        .register(registry);
    Gauge.builder(FAILED, this, OutboxMetrics::failed)
        .description("Pending attendance outbox events with at least one failed attempt")
        .register(registry);
  }

  void recordPublished() {
    published.increment();
  }

  void recordFailure() {
    errors.increment();
  }

  private double pending() {
    return snapshot().pending();
  }

  private double oldestAgeSeconds() {
    Instant oldest = snapshot().oldest();
    if (oldest == null) {
      return 0;
    }
    return Math.max(0, Duration.between(oldest, Instant.now()).toSeconds());
  }

  private double failed() {
    return snapshot().failed();
  }

  private Snapshot snapshot() {
    long pending = 0;
    long failed = 0;
    Instant oldest = null;
    List<UUID> tenants =
        dsl.fetch("select tenant_id from outbox_tenant")
            .map(record -> record.get("tenant_id", UUID.class));
    for (UUID tenantId : tenants) {
      TenantSnapshot tenant = loadTenant(tenantId);
      pending += tenant.pending();
      failed += tenant.failed();
      if (tenant.oldest() != null && (oldest == null || tenant.oldest().isBefore(oldest))) {
        oldest = tenant.oldest();
      }
    }
    return new Snapshot(pending, failed, oldest);
  }

  private TenantSnapshot loadTenant(UUID tenantId) {
    return dsl.transactionResult(
        configuration -> {
          DSLContext transaction = DSL.using(configuration);
          TenantSql.enTenant(transaction, tenantId);
          Record record =
              transaction.fetchOne(
                  "select count(*) filter (where published_at is null) as pending,"
                      + " count(*) filter (where published_at is null and attempts > 0) as failed,"
                      + " min(occurred_at) filter (where published_at is null) as oldest"
                      + " from outbox");
          if (record == null) {
            return new TenantSnapshot(0, 0, null);
          }
          @Nullable OffsetDateTime oldest = record.get("oldest", OffsetDateTime.class);
          return new TenantSnapshot(
              value(record.get("pending", Long.class)),
              value(record.get("failed", Long.class)),
              oldest == null ? null : oldest.toInstant());
        });
  }

  private static long value(@Nullable Long value) {
    return value == null ? 0 : value;
  }

  private record Snapshot(long pending, long failed, @Nullable Instant oldest) {}

  private record TenantSnapshot(long pending, long failed, @Nullable Instant oldest) {}
}
