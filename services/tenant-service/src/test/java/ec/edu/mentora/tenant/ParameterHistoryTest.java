package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory.Dated;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ParameterHistoryTest {
  private static final LocalDate ORIGIN = LocalDate.of(2000, 1, 1);
  private static final LocalDate SECOND = LocalDate.of(2026, 9, 1);
  private static final LocalDate THIRD = LocalDate.of(2027, 9, 1);

  private static ParameterVersion version(LocalDate from, int count) {
    return new ParameterVersion(
        ParameterCode.GRADING_PERIODS,
        new GradingPeriods(count, PeriodType.OTRO),
        from,
        null,
        Instant.parse("2026-12-11T10:00:00Z"),
        null);
  }

  private static int countAt(ParameterHistory history, LocalDate day) {
    return ((GradingPeriods) history.at(day).orElseThrow().version().value()).count();
  }

  private final ParameterHistory history =
      new ParameterHistory(
          ParameterCode.GRADING_PERIODS,
          List.of(version(THIRD, 2), version(ORIGIN, 3), version(SECOND, 4)));

  @Test
  void ordersTheVersionsFromTheOldestWhateverTheOrderGiven() {
    assertThat(history.all())
        .extracting(dated -> dated.version().validFrom())
        .containsExactly(ORIGIN, SECOND, THIRD);
  }

  @Test
  void aVersionStopsTheDayBeforeTheNextOneStarts() {
    assertThat(history.all())
        .extracting(Dated::validUntil)
        .containsExactly(SECOND.minusDays(1), THIRD.minusDays(1), null);
  }

  @Test
  void aDayInThePastGetsTheValueThatAppliedThen() {
    assertThat(countAt(history, LocalDate.of(2026, 8, 31))).isEqualTo(3);
    assertThat(countAt(history, SECOND)).isEqualTo(4);
    assertThat(countAt(history, LocalDate.of(2027, 8, 31))).isEqualTo(4);
    assertThat(countAt(history, THIRD)).isEqualTo(2);
    assertThat(countAt(history, LocalDate.of(2099, 1, 1))).isEqualTo(2);
  }

  @Test
  void addingALaterVersionDoesNotChangeWhatAPastDayGets() {
    int before = countAt(history, LocalDate.of(2026, 10, 1));
    ParameterHistory later =
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS,
            List.of(
                version(ORIGIN, 3),
                version(SECOND, 4),
                version(THIRD, 2),
                version(LocalDate.of(2028, 9, 1), 6)));

    assertThat(countAt(later, LocalDate.of(2026, 10, 1))).isEqualTo(before);
  }

  @Test
  void aDayBeforeTheFirstVersionHasNoValue() {
    assertThat(history.at(ORIGIN.minusDays(1))).isEmpty();
  }

  @Test
  void listsTheVersionsThatStartAfterADayWithTheNearestFirst() {
    assertThat(history.startingAfter(LocalDate.of(2026, 12, 11)))
        .extracting(dated -> dated.version().validFrom())
        .containsExactly(THIRD);
    assertThat(history.startingAfter(THIRD)).isEmpty();
  }

  @Test
  void theLatestVersionIsTheOneThatStartsLast() {
    assertThat(history.latest())
        .hasValueSatisfying(v -> assertThat(v.validFrom()).isEqualTo(THIRD));
    assertThat(new ParameterHistory(ParameterCode.GRADING_PERIODS, List.of()).latest()).isEmpty();
  }

  @Test
  void twoVersionsCannotStartOnTheSameDay() {
    assertThatThrownBy(
            () ->
                new ParameterHistory(
                    ParameterCode.GRADING_PERIODS, List.of(version(SECOND, 3), version(SECOND, 4))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVersionMustHaveAValueOfItsOwnParameterAndAUsefulDocument() {
    assertThatThrownBy(
            () ->
                new ParameterVersion(
                    ParameterCode.GRADING_PERIODS,
                    new GradingPeriods(3, PeriodType.OTRO),
                    SECOND,
                    null,
                    Instant.EPOCH,
                    "   "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new ParameterVersion(
                    ParameterCode.GRADING_PERIODS,
                    new GradingPeriods(3, PeriodType.OTRO),
                    SECOND,
                    null,
                    Instant.EPOCH,
                    "x".repeat(201)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
