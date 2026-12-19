package ec.edu.mentora.aud.application.anomaly;

import java.time.Duration;

/**
 * When a finding becomes an alert.
 *
 * @param minAccessCount accesses of one actor in a day below which nothing is unusual
 * @param factor how many times the usual daily volume of the actor is unusual
 * @param baselineDays how many days before the window set the usual volume
 * @param gapGrace how long a missing sequence number may still arrive; the partitions of the topic
 *     deliver a producer's records out of order, so a number is only missing after this time
 * @param silenceWindow how long a producer may say nothing while the others keep publishing
 */
public record AnomalyPolicy(
    long minAccessCount,
    double factor,
    int baselineDays,
    Duration gapGrace,
    Duration silenceWindow) {

  public static AnomalyPolicy standard() {
    return new AnomalyPolicy(200, 5.0, 14, Duration.ofMinutes(10), Duration.ofHours(1));
  }
}
