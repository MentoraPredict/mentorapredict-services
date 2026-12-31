package ec.edu.mentora.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Rubrica;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.platform.error.ConflictException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Optional rubric: exact 100 percent sum, replacement while draft and immutability once published.
 */
@SuppressWarnings({"NullAway", "checkstyle:ClassFanOutComplexity"})
class TareaServiceRubricaTest extends TareaServiceBaseTest {

  @Test
  void aRubricWhoseCriteriaDoNotAddUpToOneHundredIsRejectedWithAClearMessage() {
    CrearTareaCommand invalida = conRubrica(criterio("Contenido", "60"), criterio("Forma", "30"));

    assertThatThrownBy(() -> servicio.crear(invalida, "r1", docente()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("100 %")
        .hasMessageContaining("90.00");
    assertThat(tareas.guardadas).isEmpty();
    assertThat(outbox.eventos).isEmpty();

    CrearTareaCommand vacia = conRubrica();
    assertThatThrownBy(() -> servicio.crear(vacia, "r2", docente()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("al menos un criterio");
  }

  @Test
  void aValidRubricIsStoredAndCanBeReplacedWhileDraft() {
    Tarea borrador =
        servicio
            .crear(
                conRubrica(criterio("Contenido", "40"), criterio("Forma", "60")), "r-1", docente())
            .tarea();
    Rubrica rubricaInicial = borrador.rubrica();
    assertThat(rubricaInicial).isNotNull();
    assertThat(rubricaInicial.criterios()).hasSize(2);
    assertThat(rubricaInicial.totalPorcentaje()).isEqualByComparingTo("100.00");
    assertThat(rubricaInicial.criterios().get(0).descripcion()).isEqualTo("Contenido");
    assertThat(rubricaInicial.criterios().get(0).porcentajeNormalizado())
        .isEqualByComparingTo("40.00");

    Tarea conRubricaNueva =
        servicio.actualizar(
            borrador.id(),
            new ActualizarTareaCommand(
                null, null, null, null, null, List.of(criterio("Único", "100"))),
            0,
            docente());
    assertThat(conRubricaNueva.rubrica()).isNotNull();
    assertThat(conRubricaNueva.rubrica().id()).isNotEqualTo(rubricaInicial.id());
    assertThat(conRubricaNueva.rubrica().criterios()).hasSize(1);
    assertThat(conRubricaNueva.version()).isEqualTo(1);

    Tarea sinCambiosDeRubrica =
        servicio.actualizar(
            borrador.id(),
            new ActualizarTareaCommand("Ensayo corregido", null, null, null, null, null),
            1,
            docente());
    assertThat(sinCambiosDeRubrica.titulo()).isEqualTo("Ensayo corregido");
    assertThat(sinCambiosDeRubrica.rubrica()).isEqualTo(conRubricaNueva.rubrica());
    assertThat(sinCambiosDeRubrica.version()).isEqualTo(2);
    assertThat(outbox.eventos).isEmpty();
  }

  @Test
  void aPublishedRubricCanNoLongerChange() {
    Tarea borrador =
        servicio
            .crear(
                conRubrica(criterio("Contenido", "40"), criterio("Forma", "60")), "r-2", docente())
            .tarea();
    reloj.set(AHORA);
    Tarea publicada = servicio.publicar(borrador.id(), 0, null, docente()).tarea();
    assertThat(outbox.eventos).hasSize(1);

    assertThatThrownBy(
            () ->
                servicio.actualizar(
                    borrador.id(),
                    new ActualizarTareaCommand(
                        null, null, null, null, null, List.of(criterio("Nuevo", "100"))),
                    1,
                    docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> {
              assertThat(error.code()).isEqualTo("ASG-RUBRICA-PUBLICADA");
              assertThat(error.getMessage()).contains("publicada");
            });

    Tarea publicadoEditado =
        servicio.actualizar(
            borrador.id(),
            new ActualizarTareaCommand("Otro título", null, null, null, null, null),
            1,
            docente());
    assertThat(publicadoEditado.titulo()).isEqualTo("Otro título");
    assertThat(publicadoEditado.estado()).isEqualTo(EstadoTarea.PUBLICADA);
    assertThat(publicadoEditado.rubrica()).isEqualTo(publicada.rubrica());
    assertThat(outbox.eventos).hasSize(1);
  }

  private static CrearTareaCommand conRubrica(CriterioRubricaCommand... criterios) {
    return new CrearTareaCommand(
        AULA,
        UNIDAD,
        "Ensayo",
        "Descripción",
        new BigDecimal("10"),
        VENCE,
        false,
        true,
        List.of(criterios));
  }
}
