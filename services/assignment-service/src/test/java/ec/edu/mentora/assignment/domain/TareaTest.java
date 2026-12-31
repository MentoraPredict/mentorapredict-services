package ec.edu.mentora.assignment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Lifecycle, validation and visibility of the assignment aggregate. */
@SuppressFBWarnings(
    value = "RV_RETURN_VALUE_IGNORED",
    justification = "The calls are expected to throw before producing a value.")
@SuppressWarnings("NullAway") // Null arguments are part of the validation cases.
class TareaTest {

  private static final UUID ID = UUID.fromString("0190f2b4-0000-7000-8000-000000000401");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-02T12:00:00Z");
  private static final Instant VENCE = Instant.parse("2026-09-10T02:00:00Z");
  private static final ZonaHorariaInstitucion ZONA =
      ZonaHorariaInstitucion.de(ZonaHorariaInstitucion.POR_DEFECTO);

  @Test
  void aNewAssignmentIsADraftWithVersionZeroAndNoPublicationData() {
    Tarea tarea = borrador();

    assertThat(tarea.id()).isEqualTo(ID);
    assertThat(tarea.tenantId()).isEqualTo(TENANT);
    assertThat(tarea.aulaId()).isEqualTo(AULA);
    assertThat(tarea.unidadId()).isEqualTo(UNIDAD);
    assertThat(tarea.titulo()).isEqualTo("Ensayo 1");
    assertThat(tarea.descripcion()).isEqualTo("Escriba un ensayo");
    assertThat(tarea.puntajeMaximo()).isEqualByComparingTo("10.00");
    assertThat(tarea.venceEn()).isEqualTo(VENCE);
    assertThat(tarea.estado()).isEqualTo(EstadoTarea.BORRADOR);
    assertThat(tarea.publicadaEn()).isNull();
    assertThat(tarea.publicadaPor()).isNull();
    assertThat(tarea.version()).isZero();
    assertThat(tarea.creadaEn()).isEqualTo(ANTES);
    assertThat(tarea.actualizadaEn()).isEqualTo(ANTES);
    assertThat(tarea.visibleParaNoGestor()).isFalse();
  }

  @Test
  void aDraftIsHiddenButAPublishedAssignmentIsVisibleToStudents() {
    Tarea borrador = borrador();
    Tarea publicada = borrador.publicar(DOCENTE, AHORA, AHORA);

    assertThat(publicada.estado()).isEqualTo(EstadoTarea.PUBLICADA);
    assertThat(publicada.publicadaEn()).isEqualTo(AHORA);
    assertThat(publicada.publicadaPor()).isEqualTo(DOCENTE);
    assertThat(publicada.version()).isEqualTo(1);
    assertThat(publicada.creadaEn()).isEqualTo(ANTES);
    assertThat(publicada.actualizadaEn()).isEqualTo(AHORA);
    assertThat(publicada.visibleParaNoGestor()).isTrue();
    assertThat(borrador.visibleParaNoGestor()).isFalse();
  }

  @Test
  void publishingTwiceOrWithoutRequiredDataIsRejected() {
    Tarea publicada = borrador().publicar(DOCENTE, AHORA, AHORA);

    assertThatThrownBy(() -> publicada.publicar(DOCENTE, AHORA, AHORA))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("borrador");
    assertThatThrownBy(() -> borrador().publicar(null, AHORA, AHORA))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> borrador().publicar(DOCENTE, null, AHORA))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> borrador().publicar(DOCENTE, AHORA, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void showsAndEvaluatesTheDueDateInTheInstitutionZone() {
    Tarea tarea = borrador();

    assertThat(tarea.venceEnInstitucion(ZONA).toString()).isEqualTo("2026-09-09T21:00-05:00");
    assertThat(tarea.estaVencida(Instant.parse("2026-09-10T01:59:59Z"), ZONA)).isFalse();
    assertThat(tarea.estaVencida(VENCE, ZONA)).isTrue();
    assertThat(tarea.estaVencida(Instant.parse("2026-09-10T02:00:01Z"), ZONA)).isTrue();
  }

  @Test
  void editsOnlyTheProvidedFieldsAndIncrementsTheVersion() {
    Rubrica rubrica =
        Rubrica.nueva(
            UUID.randomUUID(),
            List.of(new CriterioRubrica(UUID.randomUUID(), "Contenido", new BigDecimal("100"))));
    Tarea original = borrador();

    Tarea editada =
        original.conCambios("Ensayo 2", null, new BigDecimal("20"), null, true, rubrica, AHORA);

    assertThat(editada.titulo()).isEqualTo("Ensayo 2");
    assertThat(editada.descripcion()).isEqualTo(original.descripcion());
    assertThat(editada.puntajeMaximo()).isEqualByComparingTo("20.00");
    assertThat(editada.venceEn()).isEqualTo(original.venceEn());
    assertThat(editada.permiteEntregaTardia()).isTrue();
    assertThat(editada.rubrica()).isEqualTo(rubrica);
    assertThat(editada.version()).isEqualTo(1);
    assertThat(editada.creadaEn()).isEqualTo(ANTES);
    assertThat(editada.actualizadaEn()).isEqualTo(AHORA);
    assertThat(editada.estado()).isEqualTo(EstadoTarea.BORRADOR);

    Tarea sinRubrica = editada.conCambios(null, "Otra", null, null, null, null, AHORA);
    assertThat(sinRubrica.rubrica()).isEqualTo(rubrica);
    assertThat(sinRubrica.descripcion()).isEqualTo("Otra");
    assertThat(sinRubrica.version()).isEqualTo(2);
    assertThatThrownBy(() -> editada.conCambios(null, null, null, null, null, null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsAnIncompleteAggregate() {
    assertThatThrownBy(() -> incompleta(null, EstadoTarea.BORRADOR, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> incompleta(ID, null, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> incompleta(ID, EstadoTarea.PUBLICADA, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("publicada");
    assertThatThrownBy(() -> incompleta(ID, EstadoTarea.BORRADOR, ANTES, DOCENTE))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("borrador");
  }

  @Test
  void rejectsInvalidFields() {
    assertThatThrownBy(() -> nuevaConTitulo("   "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("título");
    assertThatThrownBy(() -> nuevaConTitulo("x".repeat(201)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> nuevaConDescripcion("x".repeat(20_001)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> nuevaConPuntaje(BigDecimal.ZERO))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("0.01");
    assertThatThrownBy(() -> nuevaConPuntaje(null)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> nuevaConPuntaje(new BigDecimal("10.005")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dos decimales");
    assertThatThrownBy(() -> nuevaConPuntaje(new BigDecimal("100.01")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new Tarea(
                    ID,
                    TENANT,
                    AULA,
                    null,
                    "T",
                    null,
                    BigDecimal.ONE,
                    VENCE,
                    false,
                    EstadoTarea.BORRADOR,
                    null,
                    null,
                    DOCENTE,
                    null,
                    -1,
                    ANTES,
                    ANTES))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("versión");
  }

  @Test
  void acceptsATitleWithSurroundingSpacesAndNoUnit() {
    Tarea tarea =
        Tarea.nuevaBorrador(
            ID,
            TENANT,
            AULA,
            null,
            "  Tarea sin unidad  ",
            null,
            new BigDecimal("100"),
            VENCE,
            false,
            DOCENTE,
            null,
            ANTES);

    assertThat(tarea.titulo()).isEqualTo("Tarea sin unidad");
    assertThat(tarea.unidadId()).isNull();
    assertThat(tarea.puntajeMaximo()).isEqualByComparingTo("100.00");
  }

  private static Tarea incompleta(
      UUID id, EstadoTarea estado, Instant publicadaEn, UUID publicadaPor) {
    return new Tarea(
        id,
        TENANT,
        AULA,
        null,
        "T",
        null,
        BigDecimal.ONE,
        VENCE,
        false,
        estado,
        publicadaEn,
        publicadaPor,
        DOCENTE,
        null,
        0,
        ANTES,
        ANTES);
  }

  private static Tarea borrador() {
    return Tarea.nuevaBorrador(
        ID,
        TENANT,
        AULA,
        UNIDAD,
        "Ensayo 1",
        "Escriba un ensayo",
        new BigDecimal("10"),
        VENCE,
        false,
        DOCENTE,
        null,
        ANTES);
  }

  private static Tarea nuevaConTitulo(String titulo) {
    return Tarea.nuevaBorrador(
        ID, TENANT, AULA, null, titulo, null, BigDecimal.TEN, VENCE, false, DOCENTE, null, ANTES);
  }

  private static Tarea nuevaConDescripcion(String descripcion) {
    return Tarea.nuevaBorrador(
        ID,
        TENANT,
        AULA,
        null,
        "T",
        descripcion,
        BigDecimal.TEN,
        VENCE,
        false,
        DOCENTE,
        null,
        ANTES);
  }

  private static Tarea nuevaConPuntaje(BigDecimal puntaje) {
    return Tarea.nuevaBorrador(
        ID, TENANT, AULA, null, "T", null, puntaje, VENCE, false, DOCENTE, null, ANTES);
  }
}
