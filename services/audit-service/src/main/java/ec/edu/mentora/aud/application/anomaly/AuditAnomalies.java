package ec.edu.mentora.aud.application.anomaly;

import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.out.ActivityReader;
import ec.edu.mentora.aud.application.port.out.ActivityReader.ActorVolume;
import ec.edu.mentora.aud.application.port.out.ActivityReader.ProducerActivity;
import ec.edu.mentora.aud.application.port.out.ActivityReader.SequenceGap;
import ec.edu.mentora.aud.application.port.out.AnomalyStore;
import ec.edu.mentora.aud.application.port.out.TenantRegistry;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Finds three things in what the trail itself shows: an actor reading far more than usual, numbers
 * missing from what a producer published, and a producer that went quiet. The first one is about
 * people, the other two about the trail being complete.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class AuditAnomalies implements AnomalyUseCase {
  private static final Duration WINDOW = Duration.ofHours(24);

  private final ActivityReader activity;
  private final AnomalyStore alerts;
  private final TenantRegistry tenants;
  private final AnomalyPolicy policy;
  private final IdGenerator ids;
  private final ClockProvider clock;

  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  public AuditAnomalies(
      ActivityReader activity,
      AnomalyStore alerts,
      TenantRegistry tenants,
      AnomalyPolicy policy,
      IdGenerator ids,
      ClockProvider clock) {
    this.activity = activity;
    this.alerts = alerts;
    this.tenants = tenants;
    this.policy = policy;
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public int detectAll() {
    int raised = 0;
    for (UUID tenant : tenants.tenants()) {
      raised += TenantScope.enTenant(tenant, this::detect);
    }
    return raised;
  }

  @Override
  public Page<AnomalyAlert> list(@Nullable AnomalyType type, int limit, @Nullable String cursor) {
    return alerts.list(type, limit, cursor);
  }

  private int detect() {
    Instant now = clock.clock().instant();
    return unusualVolumes(now) + sequenceGaps(now) + silentProducers(now);
  }

  private int unusualVolumes(Instant now) {
    Instant windowStart = now.minus(WINDOW);
    Instant baselineStart = windowStart.minus(Duration.ofDays(policy.baselineDays()));
    String day = now.atZone(ZoneOffset.UTC).toLocalDate().toString();
    int raised = 0;
    for (ActorVolume volume : activity.accessVolumes(windowStart, baselineStart)) {
      double threshold =
          Math.max((double) policy.minAccessCount(), policy.factor() * volume.dailyBaseline());
      if (volume.count() > threshold
          && add(
              now,
              new Finding(
                  AnomalyType.UNUSUAL_ACCESS_VOLUME,
                  volume.actorId(),
                  null,
                  "volume:" + volume.actorId() + ":" + day,
                  Map.of(
                      "count",
                      volume.count(),
                      "dailyBaseline",
                      volume.dailyBaseline(),
                      "threshold",
                      threshold)))) {
        raised++;
      }
    }
    return raised;
  }

  private int sequenceGaps(Instant now) {
    int raised = 0;
    for (SequenceGap gap : activity.sequenceGaps(now.minus(policy.gapGrace()))) {
      if (add(
          now,
          new Finding(
              AnomalyType.SEQUENCE_GAP,
              null,
              gap.producer(),
              "gap:" + gap.producer() + ":" + gap.fromSequence() + "-" + gap.toSequence(),
              Map.of("fromSequence", gap.fromSequence(), "toSequence", gap.toSequence())))) {
        raised++;
      }
    }
    return raised;
  }

  /** A producer is silent when it spoke before, not within the window, and others did. */
  private int silentProducers(Instant now) {
    Instant limit = now.minus(policy.silenceWindow());
    List<ProducerActivity> producers = activity.producerActivity();
    boolean othersAreActive =
        producers.stream().anyMatch(producer -> !producer.lastRecordedAt().isBefore(limit));
    if (!othersAreActive) {
      return 0;
    }
    int raised = 0;
    for (ProducerActivity producer : producers) {
      if (producer.lastRecordedAt().isBefore(limit)
          && add(
              now,
              new Finding(
                  AnomalyType.SILENT_PRODUCER,
                  null,
                  producer.producer(),
                  "silent:"
                      + producer.producer()
                      + ":"
                      + producer.lastRecordedAt().getEpochSecond(),
                  Map.of("lastRecordedAt", producer.lastRecordedAt().toString())))) {
        raised++;
      }
    }
    return raised;
  }

  private boolean add(Instant now, Finding finding) {
    return alerts.add(
        new AnomalyAlert(
            ids.newId(),
            TenantContext.require(),
            finding.type(),
            now,
            finding.actorId(),
            finding.producer(),
            finding.dedupKey(),
            finding.details()));
  }

  /** What a detector found, before it has an identifier and a time. */
  private record Finding(
      AnomalyType type,
      @Nullable UUID actorId,
      @Nullable String producer,
      String dedupKey,
      Map<String, Object> details) {}
}
