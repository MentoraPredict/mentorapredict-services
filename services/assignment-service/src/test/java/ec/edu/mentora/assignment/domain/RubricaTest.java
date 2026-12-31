package ec.edu.mentora.assignment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** An optional rubric is valid only when its criteria add up to exactly 100 percent. */
@SuppressWarnings("NullAway") // Null arguments are part of the validation cases.
class RubricaTest {

  private static final UUID RUBRICA = UUID.fromString("0190f2b4-0000-7000-8000-000000000701");
  private static final UUID CRITERIO_1 = UUID.fromString("0190f2b4-0000-7000-8000-000000000711");
  private static final UUID CRITERIO_2 = UUID.fromString("0190f2b4-0000-7000-8000-000000000712");

  @Test
  void acceptsCriteriaThatAddUpToExactlyOneHundred() {
    Rubrica rubrica =
        Rubrica.nueva(
            RUBRICA,
            List.of(
                new CriterioRubrica(CRITERIO_1, "  Comprensión ", new BigDecimal("40")),
                new CriterioRubrica(CRITERIO_2, "Aplicación", new BigDecimal("60.00"))));

    assertThat(rubrica.id()).isEqualTo(RUBRICA);
    assertThat(rubrica.criterios()).hasSize(2);
    assertThat(rubrica.criterios().get(0).descripcion()).isEqualTo("Comprensión");
    assertThat(rubrica.criterios().get(0).porcentajeNormalizado()).isEqualByComparingTo("40.00");
    assertThat(rubrica.totalPorcentaje()).isEqualByComparingTo("100.00");
    assertThat(rubrica.totalPorcentaje().toPlainString()).isEqualTo("100.00");
  }

  @Test
  void rejectsASumDifferentFromOneHundredWithAClearMessage() {
    List<CriterioRubrica> criterios =
        List.of(
            new CriterioRubrica(CRITERIO_1, "Comprensión", new BigDecimal("60")),
            new CriterioRubrica(CRITERIO_2, "Aplicación", new BigDecimal("30")));

    assertThatThrownBy(() -> Rubrica.nueva(RUBRICA, criterios))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("100 %")
        .hasMessageContaining("90.00");
  }

  @Test
  void rejectsASumAboveOneHundred() {
    List<CriterioRubrica> criterios =
        List.of(
            new CriterioRubrica(CRITERIO_1, "A", new BigDecimal("70.50")),
            new CriterioRubrica(CRITERIO_2, "B", new BigDecimal("30.50")));

    assertThatThrownBy(() -> Rubrica.nueva(RUBRICA, criterios))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("100 %")
        .hasMessageContaining("101.00");
  }

  @Test
  void rejectsEmptyCriteriaAndNulls() {
    assertThatThrownBy(() -> Rubrica.nueva(RUBRICA, List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("al menos un criterio");
    assertThatThrownBy(() -> Rubrica.nueva(RUBRICA, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Rubrica.nueva(null, List.of(criterio("A", "100"))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void copiesTheCriteriaListSoLaterChangesDoNotAlterTheRubric() {
    List<CriterioRubrica> criterios = new ArrayList<>();
    criterios.add(criterio("A", "100"));
    Rubrica rubrica = Rubrica.nueva(RUBRICA, criterios);

    criterios.add(criterio("B", "50"));

    assertThat(rubrica.criterios()).hasSize(1);
    assertThatThrownBy(() -> rubrica.criterios().add(criterio("C", "1")))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void validatesEachCriterion() {
    assertThatThrownBy(() -> new CriterioRubrica(null, "A", new BigDecimal("100")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, null, new BigDecimal("100")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, "   ", new BigDecimal("100")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new CriterioRubrica(CRITERIO_1, "x".repeat(501), new BigDecimal("100")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, "A", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("porcentaje");
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, "A", new BigDecimal("0")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("0.01");
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, "A", new BigDecimal("-5")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, "A", new BigDecimal("100.01")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CriterioRubrica(CRITERIO_1, "A", new BigDecimal("10.005")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dos decimales");
  }

  @Test
  void acceptsTheBoundaryWeights() {
    assertThat(
            new CriterioRubrica(CRITERIO_1, "Todo", new BigDecimal("100")).porcentajeNormalizado())
        .isEqualByComparingTo("100.00");
    assertThat(
            new CriterioRubrica(CRITERIO_2, "Mínimo", new BigDecimal("0.01"))
                .porcentajeNormalizado())
        .isEqualByComparingTo("0.01");
  }

  private static CriterioRubrica criterio(String descripcion, String porcentaje) {
    return new CriterioRubrica(UUID.randomUUID(), descripcion, new BigDecimal(porcentaje));
  }
}
