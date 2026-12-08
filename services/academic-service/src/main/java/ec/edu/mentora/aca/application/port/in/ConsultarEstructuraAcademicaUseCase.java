package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.List;

public interface ConsultarEstructuraAcademicaUseCase {
  EstructuraAcademica consultar();

  record EstructuraAcademica(
      List<PeriodoAcademico> periodos,
      List<NivelEducativo> niveles,
      List<GradoCurso> cursos,
      List<ParaleloGrupo> grupos) {
    public EstructuraAcademica {
      periodos = List.copyOf(periodos);
      niveles = List.copyOf(niveles);
      cursos = List.copyOf(cursos);
      grupos = List.copyOf(grupos);
    }
  }
}
