package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.application.parameter.ManageParameters;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.ArchiveResult;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.ChangeResult;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.Current;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.NewVersion;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Reason;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageParametersTest {
  /** 22:00 of 2026-12-11 in Ecuador, which is already 2026-12-12 in UTC. */
  private static final Instant NOW = Instant.parse("2026-12-12T03:00:00Z");

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);

  private final UUID id = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final FakeParameterStore store = new FakeParameterStore();
  private final ManageParameters parameters =
      new ManageParameters(store, Clock.fixed(NOW, ZoneOffset.UTC));

  private static NewVersion request(int count, LocalDate from, String document) {
    return new NewVersion(new GradingPeriods(count, PeriodType.QUIMESTRAL), from, document);
  }

  private ChangeResult change(NewVersion request) {
    return parameters.change(id, author, ParameterCode.GRADING_PERIODS, request);
  }

  @Test
  void todayIsTheDayInEcuadorNotTheDayInUtc() {
    // It is the night of the 11th in Ecuador and already the 12th in UTC.
    assertThat(change(request(4, TODAY.minusDays(1), null)).verdict().reason())
        .isEqualTo(Reason.VALID_FROM_IN_THE_PAST);
    assertThat(change(request(2, TODAY, null)).verdict().reason())
        .isEqualTo(Reason.VALID_FROM_NOT_AFTER_TODAY);
    assertThat(change(request(2, TODAY.plusDays(1), null)).verdict().allowed()).isTrue();
  }

  @Test
  void aNewInstitutionHasTheInitialValueAndNothingScheduled() {
    Current periods = parameters.list(id).getFirst();

    assertThat(periods.code()).isEqualTo(ParameterCode.GRADING_PERIODS);
    assertThat(periods.current()).isNotNull();
    assertThat(periods.current().version().value())
        .isEqualTo(ParameterCatalogue.initial(ParameterCode.GRADING_PERIODS));
    assertThat(periods.scheduled()).isEmpty();
  }

  @Test
  void aVersionThatStartsLaterIsScheduledAndTodayStillHasTheOldValue() {
    LocalDate next = LocalDate.of(2027, 9, 1);

    ChangeResult result = change(request(2, next, "Resolución 12"));

    assertThat(result.verdict().allowed()).isTrue();
    assertThat(result.added()).isNotNull();
    assertThat(result.added().validUntil()).isNull();
    assertThat(result.added().version().authorId()).isEqualTo(author);
    assertThat(result.added().version().createdAt()).isEqualTo(NOW);
    assertThat(result.added().version().supportingDocument()).isEqualTo("Resolución 12");
    Current periods = parameters.list(id).getFirst();
    assertThat(periods.current().version().validFrom()).isEqualTo(ParameterCatalogue.ORIGIN);
    assertThat(periods.current().validUntil()).isEqualTo(next.minusDays(1));
    assertThat(periods.scheduled()).hasSize(1);
  }

  @Test
  void aChangeNeverAltersWhatAPastDayGets() {
    LocalDate next = LocalDate.of(2027, 9, 1);
    LocalDate past = LocalDate.of(2026, 10, 1);
    Object before =
        parameters.valueAt(id, ParameterCode.GRADING_PERIODS, past).orElseThrow().version();

    change(request(2, next, null));
    change(request(6, next.plusYears(1), null));

    assertThat(parameters.valueAt(id, ParameterCode.GRADING_PERIODS, past).orElseThrow().version())
        .isEqualTo(before);
    assertThat(parameters.history(id, ParameterCode.GRADING_PERIODS).all()).hasSize(3);
  }

  @Test
  void withoutADayTheValueIsTheOneOfToday() {
    store.seed(
        new ParameterVersion(
            ParameterCode.GRADING_PERIODS,
            new GradingPeriods(2, PeriodType.QUIMESTRAL),
            TODAY.minusDays(10),
            null,
            NOW,
            null));
    change(request(4, TODAY.plusDays(1), null));

    GradingPeriods now =
        (GradingPeriods)
            parameters
                .valueAt(id, ParameterCode.GRADING_PERIODS, null)
                .orElseThrow()
                .version()
                .value();

    assertThat(now.count()).isEqualTo(2);
  }

  @Test
  void aRefusedChangeSavesNothing() {
    ChangeResult result = change(request(4, TODAY.minusDays(1), null));

    assertThat(result.verdict().allowed()).isFalse();
    assertThat(result.added()).isNull();
    assertThat(parameters.history(id, ParameterCode.GRADING_PERIODS).all()).hasSize(1);
  }

  @Test
  void aDayBeforeTheFirstVersionHasNoValue() {
    assertThat(
            parameters.valueAt(
                id, ParameterCode.GRADING_PERIODS, ParameterCatalogue.ORIGIN.minusDays(1)))
        .isEmpty();
  }

  @Test
  void anArchivedVersionStopsCountingButStaysAndACorrectedOneCanStartTheSameDay() {
    LocalDate day = TODAY.plusDays(60);
    change(request(4, day, "Resolución equivocada"));

    ArchiveResult archived = parameters.archive(id, author, ParameterCode.GRADING_PERIODS, day);

    assertThat(archived.verdict().allowed()).isTrue();
    assertThat(archived.archived().archivedBy()).isEqualTo(author);
    assertThat(archived.archived().archivedAt()).isEqualTo(NOW);
    assertThat(archived.archived().version().supportingDocument())
        .isEqualTo("Resolución equivocada");
    assertThat(parameters.list(id).getFirst().scheduled()).isEmpty();
    assertThat(parameters.history(id, ParameterCode.GRADING_PERIODS).all()).hasSize(1);
    assertThat(parameters.archived(id, ParameterCode.GRADING_PERIODS)).hasSize(1);

    assertThat(change(request(3, day, "Resolución correcta")).verdict().allowed()).isTrue();
    assertThat(parameters.list(id).getFirst().scheduled()).hasSize(1);
  }

  @Test
  void aVersionThatAlreadyRulesCannotBeArchived() {
    ArchiveResult result =
        parameters.archive(id, author, ParameterCode.GRADING_PERIODS, ParameterCatalogue.ORIGIN);

    assertThat(result.verdict().reason()).isEqualTo(Reason.VERSION_NOT_SCHEDULED);
    assertThat(result.archived()).isNull();
    assertThat(parameters.archived(id, ParameterCode.GRADING_PERIODS)).isEmpty();
  }

  @Test
  void aDayWithoutAVersionCannotBeArchived() {
    ArchiveResult result =
        parameters.archive(id, author, ParameterCode.GRADING_PERIODS, TODAY.plusDays(5));

    assertThat(result.verdict().reason()).isEqualTo(Reason.VERSION_NOT_FOUND);
  }
}
