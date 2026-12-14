package ec.edu.mentora.classroom.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Validation of the member record and the invariant between its state and removal time. */
@SuppressWarnings("NullAway") // The null cases are the behaviour under test.
class MiembroAulaTest {

  private static final UUID AULA = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID USUARIO = UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final Instant UNIDO = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant RETIRADO = Instant.parse("2026-12-01T12:00:00Z");

  private static MiembroAula activo() {
    return new MiembroAula(
        AULA, USUARIO, RolMiembro.ESTUDIANTE, EstadoMiembro.ACTIVO, "Ana", UNIDO, null);
  }

  @Test
  void keepsTheValuesOfAnActiveMember() {
    MiembroAula miembro = activo();

    assertThat(miembro.aulaId()).isEqualTo(AULA);
    assertThat(miembro.usuarioId()).isEqualTo(USUARIO);
    assertThat(miembro.rol()).isEqualTo(RolMiembro.ESTUDIANTE);
    assertThat(miembro.estado()).isEqualTo(EstadoMiembro.ACTIVO);
    assertThat(miembro.nombreVisible()).isEqualTo("Ana");
    assertThat(miembro.unidoEn()).isEqualTo(UNIDO);
    assertThat(miembro.retiradoEn()).isNull();
    assertThat(miembro.estaActivo()).isTrue();
  }

  @Test
  void aWithdrawnMemberIsNotActive() {
    MiembroAula miembro =
        new MiembroAula(
            AULA, USUARIO, RolMiembro.ESTUDIANTE, EstadoMiembro.RETIRADO, null, UNIDO, RETIRADO);

    assertThat(miembro.estaActivo()).isFalse();
    assertThat(miembro.retiradoEn()).isEqualTo(RETIRADO);
  }

  @Test
  void acceptsAnActiveMemberWithoutDisplayName() {
    assertThat(
            new MiembroAula(
                    AULA, USUARIO, RolMiembro.DOCENTE, EstadoMiembro.ACTIVO, null, UNIDO, null)
                .nombreVisible())
        .isNull();
  }

  @Test
  void rejectsABlankDisplayName() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new MiembroAula(
                    AULA, USUARIO, RolMiembro.ESTUDIANTE, EstadoMiembro.ACTIVO, " ", UNIDO, null))
        .withMessage("The visible name cannot be blank");
  }

  @Test
  void rejectsAnActiveMemberWithRemovalTime() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new MiembroAula(
                    AULA,
                    USUARIO,
                    RolMiembro.ESTUDIANTE,
                    EstadoMiembro.ACTIVO,
                    null,
                    UNIDO,
                    RETIRADO))
        .withMessage("An active member cannot have a removal time");
  }

  @Test
  void rejectsAWithdrawnMemberWithoutRemovalTime() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new MiembroAula(
                    AULA,
                    USUARIO,
                    RolMiembro.ESTUDIANTE,
                    EstadoMiembro.RETIRADO,
                    null,
                    UNIDO,
                    null))
        .withMessage("A withdrawn member requires a removal time");
  }

  @Test
  void rejectsAMissingClassroom() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new MiembroAula(
                    null, USUARIO, RolMiembro.ESTUDIANTE, EstadoMiembro.ACTIVO, null, UNIDO, null))
        .withMessage("aulaId");
  }

  @Test
  void rejectsAMissingUser() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new MiembroAula(
                    AULA, null, RolMiembro.ESTUDIANTE, EstadoMiembro.ACTIVO, null, UNIDO, null))
        .withMessage("usuarioId");
  }

  @Test
  void rejectsAMissingRole() {
    assertThatNullPointerException()
        .isThrownBy(
            () -> new MiembroAula(AULA, USUARIO, null, EstadoMiembro.ACTIVO, null, UNIDO, null))
        .withMessage("rol");
  }

  @Test
  void rejectsAMissingState() {
    assertThatNullPointerException()
        .isThrownBy(
            () -> new MiembroAula(AULA, USUARIO, RolMiembro.ESTUDIANTE, null, null, UNIDO, null))
        .withMessage("estado");
  }

  @Test
  void rejectsAMissingJoinInstant() {
    assertThatNullPointerException()
        .isThrownBy(
            () ->
                new MiembroAula(
                    AULA, USUARIO, RolMiembro.ESTUDIANTE, EstadoMiembro.ACTIVO, null, null, null))
        .withMessage("unidoEn");
  }
}
