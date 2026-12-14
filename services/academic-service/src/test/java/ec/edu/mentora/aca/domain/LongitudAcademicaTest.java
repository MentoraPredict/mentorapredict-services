package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LongitudAcademicaTest {
  @Test
  void nombresUsanLimiteDe160PuntosDeCodigo() {
    String valido = "\uD83D\uDE00".repeat(160);
    String largo = valido + "A";
    UUID id = UUID.randomUUID();
    CodigoInstitucional codigo = new CodigoInstitucional("X");
    assertThat(new NivelEducativo(id, codigo, valido, 1, EstadoNivelEducativo.ACTIVO).nombre())
        .isEqualTo(valido);
    assertThatThrownBy(() -> new NivelEducativo(id, codigo, largo, 1, EstadoNivelEducativo.ACTIVO))
        .isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(() -> new GradoCurso(id, id, codigo, largo, 1, EstadoCurso.ACTIVO))
        .isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(
            () ->
                new PeriodoAcademico(
                    id,
                    codigo,
                    largo,
                    LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 12, 31),
                    EstadoPeriodoAcademico.PLANIFICADO,
                    0))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}
