package ec.edu.mentora.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@SuppressWarnings("NullAway")
class AbsenceRuleTest {

  private static final UUID TENANT_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID EDITOR_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final Instant UPDATED_AT = Instant.parse("2026-12-01T10:00:00Z");

  private static ReglaInasistencia rules(
      int correctionDays, int consecutiveAbsences, int warningThreshold, int criticalThreshold) {
    return new ReglaInasistencia(
        TENANT_ID,
        correctionDays,
        consecutiveAbsences,
        warningThreshold,
        criticalThreshold,
        0,
        UPDATED_AT,
        EDITOR_ID);
  }

  @Test
  void createsInstitutionalDefaults() {
    ReglaInasistencia defaults = ReglaInasistencia.porDefecto(TENANT_ID, UPDATED_AT);

    assertThat(defaults.tenantId()).isEqualTo(TENANT_ID);
    assertThat(defaults.diasCorreccion()).isEqualTo(3);
    assertThat(defaults.diasFaltaConsecutiva()).isEqualTo(3);
    assertThat(defaults.umbralPreaviso()).isEqualTo(85);
    assertThat(defaults.umbralCritico()).isEqualTo(70);
    assertThat(defaults.version()).isZero();
    assertThat(defaults.actualizadaEn()).isEqualTo(UPDATED_AT);
    assertThat(defaults.actualizadaPor()).isNull();
  }

  @Test
  void acceptsTheInclusiveConfigurationBoundaries() {
    assertThat(rules(0, 2, 0, 0).diasCorreccion()).isZero();
    assertThat(rules(30, 10, 100, 100).umbralPreaviso()).isEqualTo(100);
  }

  @Test
  void rejectsOutOfRangeConfigurationValues() {
    assertThatIllegalArgumentException().isThrownBy(() -> rules(-1, 3, 85, 70));
    assertThatIllegalArgumentException().isThrownBy(() -> rules(31, 3, 85, 70));
    assertThatIllegalArgumentException().isThrownBy(() -> rules(3, 1, 85, 70));
    assertThatIllegalArgumentException().isThrownBy(() -> rules(3, 11, 85, 70));
    assertThatIllegalArgumentException().isThrownBy(() -> rules(3, 3, -1, 70));
    assertThatIllegalArgumentException().isThrownBy(() -> rules(3, 3, 85, 101));
    assertThatIllegalArgumentException().isThrownBy(() -> rules(3, 3, 70, 71));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> new ReglaInasistencia(TENANT_ID, 3, 3, 85, 70, -1, UPDATED_AT, EDITOR_ID));
  }

  @Test
  void updatesVersionAndEditorWithoutChangingTheRuleValues() {
    ReglaInasistencia original = rules(5, 4, 90, 75).conVersion(2, UPDATED_AT, EDITOR_ID);

    ReglaInasistencia updated = original.conVersion(3, UPDATED_AT.plusSeconds(60), EDITOR_ID);

    assertThat(updated.diasCorreccion()).isEqualTo(5);
    assertThat(updated.diasFaltaConsecutiva()).isEqualTo(4);
    assertThat(updated.umbralPreaviso()).isEqualTo(90);
    assertThat(updated.umbralCritico()).isEqualTo(75);
    assertThat(updated.version()).isEqualTo(3);
    assertThat(updated.actualizadaEn()).isEqualTo(UPDATED_AT.plusSeconds(60));
    assertThat(updated.actualizadaPor()).isEqualTo(EDITOR_ID);
    assertThat(original.version()).isEqualTo(2);
  }

  @Test
  void evaluatesAbsenceAndAttendanceThresholdsAtTheirBoundaries() {
    ReglaInasistencia rules = rules(3, 3, 85, 70);

    assertThat(rules.alcanzaAlerta(2)).isFalse();
    assertThat(rules.alcanzaAlerta(3)).isTrue();
    assertThat(rules.enPreaviso(85)).isFalse();
    assertThat(rules.enPreaviso(84)).isTrue();
    assertThat(rules.enNivelCritico(70)).isFalse();
    assertThat(rules.enNivelCritico(69)).isTrue();
  }

  @Test
  void requiresAnInstitutionAndAnUpdateInstant() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new ReglaInasistencia(null, 3, 3, 85, 70, 0, UPDATED_AT, null));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new ReglaInasistencia(TENANT_ID, 3, 3, 85, 70, 0, null, null));
  }
}
