package ec.edu.mentora.aud.application.breach;

import ec.edu.mentora.aud.application.port.in.BreachUseCase;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.port.out.BreachStore;
import ec.edu.mentora.aud.application.record.OwnAccess;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.breach.AffectedResource;
import ec.edu.mentora.aud.domain.breach.Breach;
import ec.edu.mentora.aud.domain.breach.BreachReport;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Registers breaches and works out what each one reached. Telling the people concerned is not done
 * here: the list names resources, and the services that own them know whose they are.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class BreachRegistry implements BreachUseCase {
  private final BreachStore breaches;
  private final OwnAccess ownAccess;
  private final IdGenerator ids;
  private final ClockProvider clock;

  public BreachRegistry(
      BreachStore breaches, AuditRecordStore records, IdGenerator ids, ClockProvider clock) {
    this.breaches = breaches;
    this.ownAccess = new OwnAccess(records, ids, clock);
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public BreachReport register(UUID callerId, NewBreach request) {
    Breach breach =
        new Breach(
            ids.newId(),
            TenantContext.require(),
            clock.clock().instant(),
            callerId,
            request.knownAt(),
            request.summary().strip(),
            request.from(),
            request.to(),
            request.actorId(),
            request.resourceType());
    ownAccess.record(callerId, "BREACH_REGISTER", Map.of("breachId", breach.id().toString()));
    List<AffectedResource> affected =
        breaches.reached(breach.from(), breach.to(), breach.actorId(), breach.resourceType());
    breaches.add(breach, affected);
    return new BreachReport(breach, affected);
  }

  @Override
  public Page<Breach> list(UUID callerId, int limit, @Nullable String cursor) {
    ownAccess.record(callerId, "BREACH_QUERY", Map.of("limit", limit));
    return breaches.list(limit, cursor);
  }

  @Override
  public Optional<BreachReport> read(UUID callerId, UUID breachId) {
    ownAccess.record(callerId, "BREACH_READ", Map.of("breachId", breachId.toString()));
    return breaches
        .find(breachId)
        .map(breach -> new BreachReport(breach, breaches.affectedBy(breach.id())));
  }
}
