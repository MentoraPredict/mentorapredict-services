package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Role rules: only the titular teacher or an administrator changes a classroom. */
class AutorizacionAulaTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID OTRO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID ADMINISTRADOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AutorizacionAula autorizacion = new AutorizacionAula();

  @Test
  void theTitularTeacherCanCreateAndManage() {
    assertThatCode(() -> autorizacion.exigirRolCreador(actor(DOCENTE, Rol.DOCENTE)))
        .doesNotThrowAnyException();
    assertThatCode(() -> autorizacion.exigirCreador(actor(DOCENTE, Rol.DOCENTE), DOCENTE))
        .doesNotThrowAnyException();
    assertThatCode(() -> autorizacion.exigirGestor(actor(DOCENTE, Rol.DOCENTE), aula()))
        .doesNotThrowAnyException();
  }

  @Test
  void anAdministratorCanCreateAndManage() {
    assertThatCode(() -> autorizacion.exigirRolCreador(actor(ADMINISTRADOR, Rol.ADMINISTRADOR)))
        .doesNotThrowAnyException();
    assertThatCode(
            () -> autorizacion.exigirCreador(actor(ADMINISTRADOR, Rol.ADMINISTRADOR), DOCENTE))
        .doesNotThrowAnyException();
    assertThatCode(() -> autorizacion.exigirGestor(actor(ADMINISTRADOR, Rol.ADMINISTRADOR), aula()))
        .doesNotThrowAnyException();
  }

  @Test
  void anotherTeacherCannotCreateOrManage() {
    assertThatThrownBy(() -> autorizacion.exigirCreador(actor(OTRO, Rol.DOCENTE), DOCENTE))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> autorizacion.exigirGestor(actor(OTRO, Rol.DOCENTE), aula()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void aStudentCannotCreateOrManage() {
    assertThatThrownBy(() -> autorizacion.exigirRolCreador(actor(OTRO, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> autorizacion.exigirCreador(actor(OTRO, Rol.ESTUDIANTE), DOCENTE))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> autorizacion.exigirGestor(actor(OTRO, Rol.ESTUDIANTE), aula()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void theTitularTeacherAnAdministratorAndALinkedPersonCanRead() {
    assertThatCode(() -> autorizacion.exigirLectura(actor(DOCENTE, Rol.DOCENTE), aula(), false))
        .doesNotThrowAnyException();
    assertThatCode(
            () ->
                autorizacion.exigirLectura(actor(ADMINISTRADOR, Rol.ADMINISTRADOR), aula(), false))
        .doesNotThrowAnyException();
    assertThatCode(() -> autorizacion.exigirLectura(actor(OTRO, Rol.ESTUDIANTE), aula(), true))
        .doesNotThrowAnyException();
  }

  @Test
  void anUnrelatedPersonCannotRead() {
    assertThatThrownBy(() -> autorizacion.exigirLectura(actor(OTRO, Rol.ESTUDIANTE), aula(), false))
        .isInstanceOf(AccessDeniedException.class);
  }

  private static Actor actor(UUID id, Rol rol) {
    return new Actor(id, TENANT, Set.of(rol));
  }

  private static Aula aula() {
    return new Aula(
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1"),
        2026,
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1"),
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1"),
        DOCENTE,
        "Matemáticas 2A",
        "MAT-2A",
        EstadoAula.ACTIVA,
        AHORA,
        AHORA);
  }
}
