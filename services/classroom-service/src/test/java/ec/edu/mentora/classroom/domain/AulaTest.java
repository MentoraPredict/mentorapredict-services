package ec.edu.mentora.classroom.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The record is the only place where a classroom is validated, so every branch of the compact
 * constructor is part of the contract and is covered here.
 */
@SuppressWarnings("NullAway") // The null cases are the behaviour under test.
class AulaTest {

  private static final int ANIO = 2026;
  private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID PARALELO = UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final UUID ASIGNATURA = UUID.fromString("00000000-0000-0000-0000-000000000003");
  private static final UUID DOCENTE = UUID.fromString("00000000-0000-0000-0000-000000000004");
  private static final Instant CREADA = Instant.parse("2026-01-05T12:00:00Z");

  private static Aula aula(int anioLectivo, String nombre, String codigo) {
    return new Aula(
        ID,
        anioLectivo,
        PARALELO,
        ASIGNATURA,
        DOCENTE,
        nombre,
        codigo,
        EstadoAula.ACTIVA,
        CREADA,
        CREADA);
  }

  @Test
  void keepsTheValuesOfAValidClassroom() {
    Aula aula = aula(ANIO, "Mathematics", "MAT-1A");

    assertThat(aula.id()).isEqualTo(ID);
    assertThat(aula.anioLectivo()).isEqualTo(ANIO);
    assertThat(aula.paraleloId()).isEqualTo(PARALELO);
    assertThat(aula.asignaturaId()).isEqualTo(ASIGNATURA);
    assertThat(aula.docenteId()).isEqualTo(DOCENTE);
    assertThat(aula.nombre()).isEqualTo("Mathematics");
    assertThat(aula.codigo()).isEqualTo("MAT-1A");
    assertThat(aula.estado()).isEqualTo(EstadoAula.ACTIVA);
    assertThat(aula.creadaEn()).isEqualTo(CREADA);
    assertThat(aula.actualizadaEn()).isEqualTo(CREADA);
  }

  @Test
  void acceptsTheBoundariesOfTheSchoolYear() {
    assertThat(aula(2000, "Mathematics", "MAT-1A").anioLectivo()).isEqualTo(2000);
    assertThat(aula(2100, "Mathematics", "MAT-1A").anioLectivo()).isEqualTo(2100);
  }

  @Test
  void rejectsASchoolYearBefore2000() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> aula(1999, "Mathematics", "MAT-1A"))
        .withMessageContaining("1999");
  }

  @Test
  void rejectsASchoolYearAfter2100() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> aula(2101, "Mathematics", "MAT-1A"))
        .withMessageContaining("2101");
  }

  @Test
  void rejectsABlankName() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> aula(ANIO, " ", "MAT-1A"))
        .withMessage("The classroom name and code cannot be blank");
  }

  @Test
  void rejectsABlankCode() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> aula(ANIO, "Mathematics", " "))
        .withMessage("The classroom name and code cannot be blank");
  }

  @Test
  void anActiveClassroomIsNotClosed() {
    assertThat(aula(ANIO, "Mathematics", "MAT-1A").estaCerrada()).isFalse();
  }

  @Test
  void closingChangesTheStateAndKeepsTheCreationInstant() {
    Instant cierre = Instant.parse("2026-12-20T18:00:00Z");
    Aula cerrada = aula(ANIO, "Mathematics", "MAT-1A").cerrar(cierre);

    assertThat(cerrada.estaCerrada()).isTrue();
    assertThat(cerrada.estado()).isEqualTo(EstadoAula.ARCHIVADA);
    assertThat(cerrada.actualizadaEn()).isEqualTo(cierre);
    assertThat(cerrada.creadaEn()).isEqualTo(CREADA);
    assertThat(cerrada.id()).isEqualTo(ID);
  }

  @Test
  void closingAnAlreadyClosedClassroomReturnsTheSameInstance() {
    Instant cierre = Instant.parse("2026-12-20T18:00:00Z");
    Aula cerrada = aula(ANIO, "Mathematics", "MAT-1A").cerrar(cierre);

    assertThat(cerrada.cerrar(Instant.parse("2027-01-01T00:00:00Z"))).isSameAs(cerrada);
  }

  @Test
  void closingRejectsANullInstant() {
    assertThatNullPointerException()
        .isThrownBy(
            () -> {
              Aula cerrada = aula(ANIO, "Mathematics", "MAT-1A").cerrar(null);
              assertThat(cerrada).isNotNull();
            })
        .withMessage("momento");
  }

  @Test
  void rejectsANullId() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    null,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    DOCENTE,
                    "Mathematics",
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    CREADA,
                    CREADA))
        .withMessage("id");
  }

  @Test
  void rejectsANullParalelo() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    null,
                    ASIGNATURA,
                    DOCENTE,
                    "Mathematics",
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    CREADA,
                    CREADA))
        .withMessage("paraleloId");
  }

  @Test
  void rejectsANullAsignatura() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    null,
                    DOCENTE,
                    "Mathematics",
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    CREADA,
                    CREADA))
        .withMessage("asignaturaId");
  }

  @Test
  void rejectsANullDocente() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    null,
                    "Mathematics",
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    CREADA,
                    CREADA))
        .withMessage("docenteId");
  }

  @Test
  void rejectsANullName() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    DOCENTE,
                    null,
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    CREADA,
                    CREADA))
        .withMessage("nombre");
  }

  @Test
  void rejectsANullCode() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    DOCENTE,
                    "Mathematics",
                    null,
                    EstadoAula.ACTIVA,
                    CREADA,
                    CREADA))
        .withMessage("codigo");
  }

  @Test
  void rejectsANullState() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    DOCENTE,
                    "Mathematics",
                    "MAT-1A",
                    null,
                    CREADA,
                    CREADA))
        .withMessage("estado");
  }

  @Test
  void rejectsANullCreationInstant() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    DOCENTE,
                    "Mathematics",
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    null,
                    CREADA))
        .withMessage("creadaEn");
  }

  @Test
  void rejectsANullUpdateInstant() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new Aula(
                    ID,
                    ANIO,
                    PARALELO,
                    ASIGNATURA,
                    DOCENTE,
                    "Mathematics",
                    "MAT-1A",
                    EstadoAula.ACTIVA,
                    CREADA,
                    null))
        .withMessage("actualizadaEn");
  }
}
