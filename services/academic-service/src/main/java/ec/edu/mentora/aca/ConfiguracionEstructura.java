package ec.edu.mentora.aca;

import ec.edu.mentora.aca.application.ConsultarEstructuraAcademicaService;
import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionEstructura {
  private final int limite;

  ConfiguracionEstructura(@Value("${aca.estructura.max-registros:5000}") int limite) {
    this.limite = limite;
  }

  @Bean
  ConsultarEstructuraAcademicaUseCase consultarEstructuraAcademica(
      ConsultarPeriodosUseCase periodos,
      ConsultarNivelesUseCase niveles,
      ConsultarCursosUseCase cursos,
      ConsultarGruposUseCase grupos) {
    return ConsultarEstructuraAcademicaService.crear(
        new ConsultarEstructuraAcademicaService.Fuentes(periodos, niveles, cursos, grupos), limite);
  }
}
