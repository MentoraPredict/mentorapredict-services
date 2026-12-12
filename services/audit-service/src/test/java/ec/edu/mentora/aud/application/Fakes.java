package ec.edu.mentora.aud.application;

import ec.edu.mentora.aud.application.port.out.AcceptedProducers;
import ec.edu.mentora.aud.application.port.out.ActivityReader;
import ec.edu.mentora.aud.application.port.out.AnomalyStore;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.port.out.CheckpointSigner;
import ec.edu.mentora.aud.application.port.out.CheckpointStore;
import ec.edu.mentora.aud.application.port.out.RejectionLog;
import ec.edu.mentora.aud.application.port.out.TenantRegistry;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.integrity.ChainBreak;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** In-memory ports for the tests of the use cases. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class Fakes {
  static final Instant NOW = Instant.parse("2026-12-11T15:00:00Z");

  private Fakes() {}

  static ClockProvider clock() {
    return () -> Clock.fixed(NOW, ZoneOffset.UTC);
  }

  /** The chain of one institution, kept in a list. Its hashes are made up from the number. */
  static final class Records implements AuditRecordStore {
    final List<AuditEntry> entries = new ArrayList<>();
    final Set<UUID> ids = new HashSet<>();
    final List<UUID> tenantsSeen = new ArrayList<>();
    @Nullable ChainBreak broken;
    @Nullable RuntimeException failure;
    final List<Long> alteredHashes = new ArrayList<>();
    boolean listed;

    @Override
    public boolean append(AuditEntry entry) {
      if (failure != null) {
        throw failure;
      }
      tenantsSeen.add(TenantContext.require());
      if (!ids.add(entry.id())) {
        return false;
      }
      entries.add(entry);
      return true;
    }

    @Override
    public Page<AuditRecord> list(RecordFilter filter, int limit, @Nullable String cursor) {
      listed = true;
      return new Page<>(List.of(), null);
    }

    @Override
    public Optional<AuditRecord> find(UUID recordId) {
      return Optional.empty();
    }

    @Override
    public Optional<ChainBreak> firstBreak(long fromNumber) {
      return Optional.ofNullable(broken);
    }

    @Override
    public long lastNumber() {
      return entries.size();
    }

    @Override
    public Optional<String> hashOf(long number) {
      if (number < 1 || number > entries.size()) {
        return Optional.empty();
      }
      return Optional.of((alteredHashes.contains(number) ? "x" : "") + hashFor(number));
    }

    static String hashFor(long number) {
      return String.format("%064x", number);
    }
  }

  /** The checkpoints of one institution. */
  static final class Checkpoints implements CheckpointStore {
    final List<IntegrityCheckpoint> items = new ArrayList<>();

    @Override
    public Optional<IntegrityCheckpoint> last() {
      return items.isEmpty() ? Optional.empty() : Optional.of(items.getLast());
    }

    @Override
    public void append(IntegrityCheckpoint checkpoint) {
      items.add(checkpoint);
    }

    @Override
    public Page<IntegrityCheckpoint> list(int limit, @Nullable String cursor) {
      return new Page<>(List.copyOf(items), null);
    }

    @Override
    public List<IntegrityCheckpoint> all() {
      return List.copyOf(items);
    }
  }

  /** A signer whose signature is the content with a prefix, so a changed content fails. */
  static final class Signer implements CheckpointSigner {
    @Override
    public String keyId() {
      return "test-key";
    }

    @Override
    public String sign(String content) {
      return "sig:" + content;
    }

    @Override
    public boolean verify(String keyId, String content, String signature) {
      return keyId.equals("test-key") && signature.equals("sig:" + content);
    }
  }

  /** Keeps the alerts and recognises a repeated finding by its key. */
  static final class Alerts implements AnomalyStore {
    final List<AnomalyAlert> items = new ArrayList<>();
    private final Set<String> keys = new HashSet<>();

    @Override
    public boolean add(AnomalyAlert alert) {
      if (!keys.add(alert.tenantId() + alert.dedupKey())) {
        return false;
      }
      items.add(alert);
      return true;
    }

    @Override
    public Page<AnomalyAlert> list(@Nullable AnomalyType type, int limit, @Nullable String cursor) {
      return new Page<>(
          items.stream().filter(alert -> type == null || alert.type() == type).toList(), null);
    }
  }

  /** The institutions that have records. */
  static final class Tenants implements TenantRegistry {
    private final List<UUID> tenants;

    Tenants(UUID... tenants) {
      this.tenants = List.of(tenants);
    }

    @Override
    public List<UUID> tenants() {
      return tenants;
    }
  }

  /** The services that may write, and the messages that were turned away. */
  static final class Producers implements AcceptedProducers, RejectionLog {
    private final Set<String> accepted;
    final List<String> rejected = new ArrayList<>();

    Producers(String... accepted) {
      this.accepted = Set.of(accepted);
    }

    @Override
    public boolean accepts(String producer) {
      return accepted.contains(producer);
    }

    @Override
    public void add(String source, String reason) {
      rejected.add(source + ": " + reason);
    }
  }

  /** What the stored records show, as the test sets it. */
  static final class Activity implements ActivityReader {
    List<ActorVolume> volumes = List.of();
    List<SequenceGap> gaps = List.of();
    List<ProducerActivity> producers = List.of();
    @Nullable Instant settledBefore;

    @Override
    public List<ActorVolume> accessVolumes(Instant windowStart, Instant baselineStart) {
      return volumes;
    }

    @Override
    public List<SequenceGap> sequenceGaps(Instant settledBefore) {
      this.settledBefore = settledBefore;
      return gaps;
    }

    @Override
    public List<ProducerActivity> producerActivity() {
      return producers;
    }
  }
}
