package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.DatosParaleloGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PruebaDeIntegracion
class PersistenciaGrupoIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ParaleloGrupoRepositoryPort grupos;

  @Test
  void guardaConsultaYActualizaCupoConVersionOptimista() {
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    UUID grupo = UUID.randomUUID();
    TenantContext.set(UUID.randomUUID());
    try {
      niveles.guardar(DatosCatalogo.nivel(nivel));
      cursos.guardar(DatosCatalogo.curso(curso, nivel));
      periodos.guardar(DatosPeriodo.periodo(periodo));
      grupos.guardar(
          ParaleloGrupo.planificado(grupo, periodo, curso, new DatosParaleloGrupo("A", 30)));
      assertThat(grupos.buscar(grupo)).isPresent();
      assertThat(grupos.actualizarCupo(grupo, 35, 0)).isEqualTo(1);
      assertThat(grupos.actualizarCupo(grupo, 40, 0)).isZero();
      assertThat(grupos.buscar(grupo).orElseThrow().cupo().capacidad()).isEqualTo(35);
    } finally {
      TenantContext.clear();
    }
  }
}
