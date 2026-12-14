package ec.edu.mentora.aca;

import ec.edu.mentora.aca.application.ActivarPeriodoService;
import ec.edu.mentora.aca.application.ActualizarPeriodoService;
import ec.edu.mentora.aca.application.AnularPeriodoService;
import ec.edu.mentora.aca.application.CerrarPeriodoService;
import ec.edu.mentora.aca.application.ConsultarPeriodosService;
import ec.edu.mentora.aca.application.CrearPeriodoService;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.AnularPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.id.IdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionCrearPeriodo {
  @Bean
  CrearPeriodoUseCase crearPeriodo(PeriodoAcademicoRepositoryPort repositorio, IdGenerator ids) {
    return new CrearPeriodoService(repositorio, ids);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionConsultarPeriodos {
  @Bean
  ConsultarPeriodosUseCase consultarPeriodos(PeriodoAcademicoRepositoryPort repositorio) {
    return new ConsultarPeriodosService(repositorio);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionActualizarPeriodo {
  @Bean
  ActualizarPeriodoUseCase actualizarPeriodo(PeriodoAcademicoRepositoryPort repositorio) {
    return new ActualizarPeriodoService(repositorio);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionActivarPeriodo {
  @Bean
  ActivarPeriodoUseCase activarPeriodo(
      PeriodoAcademicoRepositoryPort repositorio, EventosAcademicosPort eventos) {
    return new ActivarPeriodoService(repositorio, eventos);
  }

  @Bean
  CerrarPeriodoUseCase cerrarPeriodo(
      PeriodoAcademicoRepositoryPort periodos,
      ParaleloGrupoRepositoryPort grupos,
      EventosAcademicosPort eventos) {
    return new CerrarPeriodoService(periodos, grupos, eventos);
  }

  @Bean
  AnularPeriodoUseCase anularPeriodo(
      PeriodoAcademicoRepositoryPort periodos, ParaleloGrupoRepositoryPort grupos) {
    return new AnularPeriodoService(periodos, grupos);
  }
}
