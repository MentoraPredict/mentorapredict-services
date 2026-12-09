package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.error.ConflictException;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Shared access rules of units, announcements, calendar and activity. */
class AccesoAulaTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID AJENO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e3");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AulaRepository aulas = mock(AulaRepository.class);
  private final MiembroAulaRepository miembros = mock(MiembroAulaRepository.class);
  private final AccesoAula acceso = new AccesoAula(aulas, miembros, new AutorizacionAula());

  @BeforeEach
  void preparar() {
    when(aulas.findById(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
  }

  @Test
  void aClosedClassroomRejectsContentChanges() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ARCHIVADA)));

    assertThatThrownBy(() -> acceso.cargarParaEscritura(AULA, actor(DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void onlyAMemberOrTheTitularTeacherReadsAnnouncements() {
    when(miembros.esMiembroActivo(AULA, ESTUDIANTE)).thenReturn(true);

    assertThat(acceso.cargarYExigirMiembro(AULA, actor(ESTUDIANTE, Rol.ESTUDIANTE)).id())
        .isEqualTo(AULA);
    assertThat(acceso.cargarYExigirMiembro(AULA, actor(DOCENTE, Rol.DOCENTE)).id()).isEqualTo(AULA);
    assertThatThrownBy(() -> acceso.cargarYExigirMiembro(AULA, actor(AJENO, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void aRepresentativeReadsTheClassroomButNotItsActivity() {
    when(miembros.esRepresentanteDeMiembro(AULA, AJENO)).thenReturn(true);

    assertThat(acceso.cargarYExigirLectura(AULA, actor(AJENO, Rol.REPRESENTANTE)).id())
        .isEqualTo(AULA);
    assertThatThrownBy(
            () -> acceso.cargarYExigirLecturaActividad(AULA, actor(AJENO, Rol.REPRESENTANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void aRepresentativeCannotRegisterActivity() {
    when(miembros.esMiembroActivo(AULA, AJENO)).thenReturn(false);

    assertThatThrownBy(
            () -> acceso.cargarYExigirEscrituraActividad(AULA, actor(AJENO, Rol.REPRESENTANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  private static Actor actor(UUID id, Rol rol) {
    return new Actor(id, TENANT, Set.of(rol));
  }

  private static Aula aula(EstadoAula estado) {
    return new Aula(
        AULA,
        2026,
        UUID.randomUUID(),
        UUID.randomUUID(),
        DOCENTE,
        "Matematicas 2A",
        "MAT-2A",
        estado,
        AHORA,
        AHORA);
  }
}
