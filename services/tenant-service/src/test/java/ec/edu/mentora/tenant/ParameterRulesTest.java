package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Reason;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ParameterRulesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);

  private static ParameterVersion version(LocalDate from) {
    return new ParameterVersion(
        ParameterCode.GRADING_PERIODS,
        new GradingPeriods(3, PeriodType.TRIMESTRAL),
        from,
        null,
        Instant.EPOCH,
        null);
  }

  private static ParameterHistory history(LocalDate... starts) {
    return new ParameterHistory(
        ParameterCode.GRADING_PERIODS,
        java.util.Arrays.stream(starts).map(ParameterRulesTest::version).toList());
  }

  @Test
  void aVersionThatStartsTodayOrLaterAfterTheLatestIsAllowed() {
    ParameterHistory initial = history(ParameterCatalogue.ORIGIN);

    assertThat(ParameterRules.check(initial, TODAY, TODAY).allowed()).isTrue();
    assertThat(ParameterRules.check(initial, TODAY.plusDays(1), TODAY).allowed()).isTrue();
  }

  @Test
  void aVersionThatStartsBeforeTodayIsRefused() {
    assertThat(
            ParameterRules.check(history(ParameterCatalogue.ORIGIN), TODAY.minusDays(1), TODAY)
                .reason())
        .isEqualTo(Reason.VALID_FROM_IN_THE_PAST);
  }

  @Test
  void aVersionThatDoesNotStartAfterTheLatestIsRefused() {
    ParameterHistory scheduled = history(ParameterCatalogue.ORIGIN, TODAY.plusDays(30));

    assertThat(ParameterRules.check(scheduled, TODAY.plusDays(30), TODAY).reason())
        .isEqualTo(Reason.VALID_FROM_NOT_AFTER_LATEST);
    assertThat(ParameterRules.check(scheduled, TODAY.plusDays(10), TODAY).reason())
        .isEqualTo(Reason.VALID_FROM_NOT_AFTER_LATEST);
    assertThat(ParameterRules.check(scheduled, TODAY.plusDays(31), TODAY).allowed()).isTrue();
  }

  @Test
  void theDayInThePastIsCheckedBeforeTheOrder() {
    assertThat(ParameterRules.check(history(TODAY.plusDays(5)), TODAY.minusDays(1), TODAY).reason())
        .isEqualTo(Reason.VALID_FROM_IN_THE_PAST);
  }

  @Test
  void anEmptyHistoryAcceptsAnyVersionFromToday() {
    assertThat(
            ParameterRules.check(
                    new ParameterHistory(ParameterCode.GRADING_PERIODS, List.of()), TODAY, TODAY)
                .allowed())
        .isTrue();
  }

  @Test
  void theInitialValueIsThreeTermsFromTheOrigin() {
    assertThat(ParameterCatalogue.initial(ParameterCode.GRADING_PERIODS))
        .isEqualTo(new GradingPeriods(3, PeriodType.TRIMESTRAL));
    assertThat(ParameterCatalogue.ORIGIN).isEqualTo(LocalDate.of(2000, 1, 1));
  }
}
