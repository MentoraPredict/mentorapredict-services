package ec.edu.mentora.aud.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Measures what the stored records show, for the current institution. */
public interface ActivityReader {

  /**
   * How many records of access each actor made from {@code windowStart} on, with the average per
   * day of the period from {@code baselineStart} to {@code windowStart}.
   */
  List<ActorVolume> accessVolumes(Instant windowStart, Instant baselineStart);

  /** The numbers missing in the sequence of each producer, among records stored before a limit. */
  List<SequenceGap> sequenceGaps(Instant settledBefore);

  /** When each producer last had a record stored. */
  List<ProducerActivity> producerActivity();

  /**
   * An actor and how much they accessed.
   *
   * @param actorId the actor
   * @param count records of access in the window
   * @param dailyBaseline average records of access per day before the window
   */
  record ActorVolume(UUID actorId, long count, double dailyBaseline) {}

  /**
   * Numbers missing between two stored ones of the same producer.
   *
   * @param producer the producer
   * @param fromSequence the first missing number
   * @param toSequence the last missing number
   */
  record SequenceGap(String producer, long fromSequence, long toSequence) {}

  /**
   * The last time a producer was heard.
   *
   * @param producer the producer
   * @param lastRecordedAt when its latest record was stored
   */
  record ProducerActivity(String producer, Instant lastRecordedAt) {}
}
