package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase.EstructuraAcademica;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.transaction.annotation.Transactional;

/** Reads the complete structure scoped to the tenant established by the trusted inbound adapter. */
public class ConsultarEstructuraAcademicaService implements ConsultarEstructuraAcademicaUseCase {
  private final ConsultarPeriodosUseCase periodos;
  private final ConsultarNivelesUseCase niveles;
  private final ConsultarCursosUseCase cursos;
  private final ConsultarGruposUseCase grupos;

  public ConsultarEstructuraAcademicaService(
      ConsultarPeriodosUseCase periodos,
      ConsultarNivelesUseCase niveles,
      ConsultarCursosUseCase cursos,
      ConsultarGruposUseCase grupos) {
    this.periodos = periodos;
    this.niveles = niveles;
    this.cursos = cursos;
    this.grupos = grupos;
  }

  @Override
  @Transactional(readOnly = true)
  public EstructuraAcademica consultar() {
    TenantContext.require();
    return new EstructuraAcademica(
        periodos.listar(), niveles.listar(), cursos.listarTodos(), grupos.listarTodos());
  }
}
