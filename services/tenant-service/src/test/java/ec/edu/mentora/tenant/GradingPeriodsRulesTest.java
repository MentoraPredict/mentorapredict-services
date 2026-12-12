package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriodsRules;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Reason;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class GradingPeriodsRulesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);
  private static final Classification PUBLIC_ORDINARY = new Classification(Funding.FISCAL, null);

  private static Reason check(int count, Classification classification) {
    return GradingPeriodsRules.check(new GradingPeriods(count, PeriodType.OTRO), classification);
  }

  private static ParameterVersion version(LocalDate from, int count) {
    return new ParameterVersion(
        ParameterCode.GRADING_PERIODS,
        new GradingPeriods(count, PeriodType.OTRO),
        from,
        null,
        Instant.EPOCH,
        null);
  }

  @Test
  void anOrdinaryPublicSchoolHasExactlyThree() {
    assertThat(check(3, PUBLIC_ORDINARY)).isEqualTo(Reason.ALLOWED);
    assertThat(check(2, PUBLIC_ORDINARY)).isEqualTo(Reason.PERIODS_MUST_BE_THREE);
    assertThat(check(4, PUBLIC_ORDINARY)).isEqualTo(Reason.PERIODS_MUST_BE_THREE);
  }

  @Test
  void aPublicSchoolWithTheOrdinaryModelAndOfferWrittenOutIsTheSameAsWithoutThem() {
    Classification written =
        new Classification(Funding.FISCAL, null, EducationModel.HISPANA, OfferType.ORDINARIA);

    assertThat(check(4, written)).isEqualTo(Reason.PERIODS_MUST_BE_THREE);
  }

  @Test
  void anInterculturalBilingualOrExtraordinaryPublicSchoolChoosesFromTwo() {
    Classification bilingual =
        new Classification(Funding.FISCAL, null, EducationModel.INTERCULTURAL_BILINGUE, null);
    Classification extraordinary =
        new Classification(Funding.FISCAL, null, null, OfferType.EXTRAORDINARIA);

    for (Classification classification : List.of(bilingual, extraordinary)) {
      assertThat(check(2, classification)).isEqualTo(Reason.ALLOWED);
      assertThat(check(3, classification)).isEqualTo(Reason.ALLOWED);
      assertThat(check(12, classification)).isEqualTo(Reason.ALLOWED);
      assertThat(check(1, classification)).isEqualTo(Reason.PERIODS_OUT_OF_RANGE);
    }
  }

  @Test
  void aSchoolThatIsNotPublicChoosesFromTwoToTwelve() {
    for (Funding funding : List.of(Funding.FISCOMISIONAL, Funding.MUNICIPAL, Funding.PARTICULAR)) {
      Classification classification = new Classification(funding, null);
      assertThat(check(1, classification)).isEqualTo(Reason.PERIODS_OUT_OF_RANGE);
      assertThat(check(2, classification)).isEqualTo(Reason.ALLOWED);
      assertThat(check(5, classification)).isEqualTo(Reason.ALLOWED);
      assertThat(check(12, classification)).isEqualTo(Reason.ALLOWED);
    }
  }

  @Test
  void withoutAFundingNothingIsAllowed() {
    assertThat(check(3, new Classification(null, null))).isEqualTo(Reason.FUNDING_NOT_REGISTERED);
  }

  @Test
  void aClassificationContradictsThePeriodsInForceOrScheduled() {
    ParameterHistory fourNow =
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS, List.of(version(ParameterCatalogue.ORIGIN, 4)));
    ParameterHistory fourLater =
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS,
            List.of(version(ParameterCatalogue.ORIGIN, 3), version(TODAY.plusDays(40), 4)));
    ParameterHistory fourBeforeThree =
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS,
            List.of(version(ParameterCatalogue.ORIGIN, 4), version(TODAY.minusDays(30), 3)));

    assertThat(GradingPeriodsRules.contradicts(PUBLIC_ORDINARY, fourNow, TODAY)).isTrue();
    assertThat(GradingPeriodsRules.contradicts(PUBLIC_ORDINARY, fourLater, TODAY)).isTrue();
    assertThat(GradingPeriodsRules.contradicts(PUBLIC_ORDINARY, fourBeforeThree, TODAY)).isFalse();
  }

  @Test
  void aClassificationThatIsNotAnOrdinaryPublicSchoolContradictsNothing() {
    ParameterHistory four =
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS, List.of(version(ParameterCatalogue.ORIGIN, 4)));

    assertThat(
            GradingPeriodsRules.contradicts(
                new Classification(Funding.PARTICULAR, null), four, TODAY))
        .isFalse();
    assertThat(
            GradingPeriodsRules.contradicts(
                new Classification(Funding.FISCAL, null, null, OfferType.EXTRAORDINARIA),
                four,
                TODAY))
        .isFalse();
  }
}
