package ec.edu.mentora.assignment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Local AUL projections used to authorize assignments. */
@SuppressWarnings("NullAway") // Null constructor arguments are part of the validation cases.
class ModelosProyectadosTest {

  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID OTRO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final Instant PUBLICADA = Instant.parse("2026-09-01T12:00:00Z");

  @Test
  void aClassroomKnowsItsTitularTeacher() {
    AulaProyectada aula = new AulaProyectada(AULA, DOCENTE, "Aula 1", "ACTIVA");

    assertThat(aula.aulaId()).isEqualTo(AULA);
    assertThat(aula.docenteId()).isEqualTo(DOCENTE);
    assertThat(aula.nombre()).isEqualTo("Aula 1");
    assertThat(aula.estado()).isEqualTo("ACTIVA");
    assertThat(aula.esTitular(DOCENTE)).isTrue();
    assertThat(aula.esTitular(OTRO)).isFalse();
    assertThat(aula.estaCerrada()).isFalse();
    assertThat(new AulaProyectada(AULA, DOCENTE, "Aula 1", "ARCHIVADA").estaCerrada()).isTrue();
  }

  @Test
  void aClassroomRequiresIdTeacherNameAndState() {
    assertThatThrownBy(() -> new AulaProyectada(null, DOCENTE, "Aula", "ACTIVA"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new AulaProyectada(AULA, null, "Aula", "ACTIVA"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new AulaProyectada(AULA, DOCENTE, null, "ACTIVA"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new AulaProyectada(AULA, DOCENTE, "Aula", null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aUnitRequiresIdClassroomTitleAndPublicationTime() {
    UnidadProyectada unidad = new UnidadProyectada(UNIDAD, AULA, "Unidad 1", 1, PUBLICADA);

    assertThat(unidad.unidadId()).isEqualTo(UNIDAD);
    assertThat(unidad.aulaId()).isEqualTo(AULA);
    assertThat(unidad.titulo()).isEqualTo("Unidad 1");
    assertThat(unidad.orden()).isEqualTo(1);
    assertThat(unidad.publicadaEn()).isEqualTo(PUBLICADA);
    assertThatThrownBy(() -> new UnidadProyectada(null, AULA, "Unidad", 1, PUBLICADA))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new UnidadProyectada(UNIDAD, null, "Unidad", 1, PUBLICADA))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new UnidadProyectada(UNIDAD, AULA, null, 1, PUBLICADA))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new UnidadProyectada(UNIDAD, AULA, "Unidad", 1, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
