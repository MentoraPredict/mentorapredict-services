package ec.edu.mentora.tenant.application.parameter;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase;
import ec.edu.mentora.tenant.application.port.out.ParameterStorePort;
import ec.edu.mentora.tenant.domain.institution.SchoolCalendar;
import ec.edu.mentora.tenant.domain.parameter.Archival;
import ec.edu.mentora.tenant.domain.parameter.ArchivedVersion;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory.Dated;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Verdict;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reads the parameters of the institution and adds versions to them. The day that counts as today
 * is the one of the institution, in Ecuador, not the one of the server.
 */
@UseCase
public final class ManageParameters implements ParameterUseCase {
  private final ParameterStorePort store;
  private final Clock clock;

  public ManageParameters(ParameterStorePort store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  @Override
  public List<Current> list(UUID institutionId) {
    LocalDate today = today();
    return Arrays.stream(ParameterCode.values())
        .map(
            code -> {
              ParameterHistory history = store.history(institutionId, code);
              return new Current(
                  code, history.at(today).orElse(null), history.startingAfter(today));
            })
        .toList();
  }

  @Override
  public Optional<Dated> valueAt(UUID institutionId, ParameterCode code, @Nullable LocalDate day) {
    return store.history(institutionId, code).at(day == null ? today() : day);
  }

  @Override
  public ParameterHistory history(UUID institutionId, ParameterCode code) {
    return store.history(institutionId, code);
  }

  @Override
  public ChangeResult change(
      UUID institutionId, @Nullable UUID authorId, ParameterCode code, NewVersion request) {
    ParameterVersion version =
        new ParameterVersion(
            code,
            request.value(),
            request.validFrom(),
            authorId,
            clock.instant(),
            request.supportingDocument());
    Verdict verdict = store.save(institutionId, version, today());
    if (!verdict.allowed()) {
      return new ChangeResult(verdict, null);
    }
    Dated added =
        store.history(institutionId, code).all().stream()
            .filter(dated -> dated.version().validFrom().equals(request.validFrom()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("The version that was added is missing"));
    return new ChangeResult(verdict, added);
  }

  @Override
  public List<ArchivedVersion> archived(UUID institutionId, ParameterCode code) {
    return store.archived(institutionId, code);
  }

  @Override
  public ArchiveResult archive(
      UUID institutionId, @Nullable UUID authorId, ParameterCode code, LocalDate validFrom) {
    Verdict verdict =
        store.archive(
            institutionId, code, validFrom, new Archival(authorId, clock.instant(), today()));
    if (!verdict.allowed()) {
      return new ArchiveResult(verdict, null);
    }
    ArchivedVersion archived =
        store.archived(institutionId, code).stream()
            .filter(each -> each.version().validFrom().equals(validFrom))
            .reduce((older, newer) -> newer)
            .orElseThrow(() -> new IllegalStateException("The version archived is missing"));
    return new ArchiveResult(verdict, archived);
  }

  private LocalDate today() {
    return SchoolCalendar.dayOf(clock.instant());
  }
}
