package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aud.application.anomaly.AnomalyPolicy;
import ec.edu.mentora.aud.application.anomaly.AuditAnomalies;
import ec.edu.mentora.aud.application.port.out.ActivityReader.ActorVolume;
import ec.edu.mentora.aud.application.port.out.ActivityReader.ProducerActivity;
import ec.edu.mentora.aud.application.port.out.ActivityReader.SequenceGap;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What the trail itself shows: odd volumes, missing numbers and silent producers. */
class AuditAnomaliesTest {
  private final UUID tenant = UUID.randomUUID();
  private final Fakes.Activity activity = new Fakes.Activity();
  private final Fakes.Alerts alerts = new Fakes.Alerts();
  private final AnomalyPolicy policy =
      new AnomalyPolicy(100, 5.0, 14, Duration.ofMinutes(10), Duration.ofHours(1));
  private final AuditAnomalies anomalies =
      new AuditAnomalies(
          activity, alerts, new Fakes.Tenants(tenant), policy, UUID::randomUUID, Fakes.clock());

  @Test
  void anActorFarAboveTheirUsualVolumeAndTheMinimumRaisesAnAlert() {
    UUID unusual = UUID.randomUUID();
    activity.volumes =
        List.of(
            new ActorVolume(unusual, 500, 10),
            // Many accesses, but under the minimum.
            new ActorVolume(UUID.randomUUID(), 90, 2),
            // Over the minimum, but this is what the actor does every day.
            new ActorVolume(UUID.randomUUID(), 300, 100));

    assertThat(anomalies.detectAll()).isEqualTo(1);

    assertThat(alerts.items)
        .singleElement()
        .satisfies(
            alert -> {
              assertThat(alert.type()).isEqualTo(AnomalyType.UNUSUAL_ACCESS_VOLUME);
              assertThat(alert.actorId()).isEqualTo(unusual);
              assertThat(alert.details()).containsEntry("count", 500L);
              assertThat(alert.details()).containsEntry("threshold", 100.0);
            });
  }

  @Test
  void theUsualVolumeRaisesTheThresholdAboveTheMinimum() {
    activity.volumes = List.of(new ActorVolume(UUID.randomUUID(), 400, 100));

    assertThat(anomalies.detectAll()).isZero();

    activity.volumes = List.of(new ActorVolume(UUID.randomUUID(), 501, 100));

    assertThat(anomalies.detectAll()).isEqualTo(1);
  }

  @Test
  void theSameFindingIsNotRaisedTwice() {
    activity.volumes = List.of(new ActorVolume(UUID.randomUUID(), 500, 10));
    activity.gaps = List.of(new SequenceGap("people-service", 4, 6));

    assertThat(anomalies.detectAll()).isEqualTo(2);
    assertThat(anomalies.detectAll()).isZero();
    assertThat(alerts.items).hasSize(2);
  }

  @Test
  void aGapIsOnlyLookedForAmongRecordsOlderThanTheGracePeriod() {
    activity.gaps = List.of(new SequenceGap("people-service", 4, 6));

    anomalies.detectAll();

    assertThat(activity.settledBefore).isEqualTo(Fakes.NOW.minus(Duration.ofMinutes(10)));
    assertThat(alerts.items)
        .singleElement()
        .satisfies(
            alert -> {
              assertThat(alert.type()).isEqualTo(AnomalyType.SEQUENCE_GAP);
              assertThat(alert.producer()).isEqualTo("people-service");
              assertThat(alert.details()).containsEntry("fromSequence", 4L);
              assertThat(alert.details()).containsEntry("toSequence", 6L);
            });
  }

  @Test
  void aProducerThatWentQuietWhileOthersKeptPublishingIsReported() {
    activity.producers =
        List.of(
            new ProducerActivity("people-service", Fakes.NOW.minus(Duration.ofHours(3))),
            new ProducerActivity("identity-service", Fakes.NOW.minus(Duration.ofMinutes(2))));

    assertThat(anomalies.detectAll()).isEqualTo(1);

    assertThat(alerts.items)
        .singleElement()
        .satisfies(
            alert -> {
              assertThat(alert.type()).isEqualTo(AnomalyType.SILENT_PRODUCER);
              assertThat(alert.producer()).isEqualTo("people-service");
            });
  }

  @Test
  void whenEveryoneIsQuietNobodyIsSingledOut() {
    activity.producers =
        List.of(
            new ProducerActivity("people-service", Fakes.NOW.minus(Duration.ofHours(3))),
            new ProducerActivity("identity-service", Fakes.NOW.minus(Duration.ofHours(5))));

    assertThat(anomalies.detectAll()).isZero();
  }

  @Test
  void aNewFindingAboutTheSameProducerAfterItSpokeAgainIsAnotherAlert() {
    activity.producers =
        List.of(
            new ProducerActivity("people-service", Fakes.NOW.minus(Duration.ofHours(3))),
            new ProducerActivity("identity-service", Fakes.NOW));
    anomalies.detectAll();

    activity.producers =
        List.of(
            new ProducerActivity("people-service", Fakes.NOW.minus(Duration.ofHours(2))),
            new ProducerActivity("identity-service", Fakes.NOW));

    assertThat(anomalies.detectAll()).isEqualTo(1);
  }
}
