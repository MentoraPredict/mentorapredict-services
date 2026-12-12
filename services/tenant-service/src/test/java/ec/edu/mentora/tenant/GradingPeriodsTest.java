package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GradingPeriodsTest {

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 12})
  void acceptsACountInsideTheTechnicalRange(int count) {
    assertThat(new GradingPeriods(count, PeriodType.OTRO).count()).isEqualTo(count);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 0, 13, 100})
  void rejectsACountOutsideTheRange(int count) {
    assertThatThrownBy(() -> new GradingPeriods(count, PeriodType.TRIMESTRAL))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void belongsToTheGradingPeriodsParameter() {
    assertThat(new GradingPeriods(3, PeriodType.TRIMESTRAL).code())
        .isEqualTo(ParameterCode.GRADING_PERIODS);
  }

  @Test
  void findsAParameterByItsCodeAndOnlyByItsExactCode() {
    assertThat(ParameterCode.find("GRADING_PERIODS")).contains(ParameterCode.GRADING_PERIODS);
    assertThat(ParameterCode.find("grading_periods")).isEmpty();
    assertThat(ParameterCode.find("OTHER")).isEmpty();
  }
}
