package ec.edu.mentora.aca;

import ec.edu.mentora.aca.application.AbrirGrupoService;
import ec.edu.mentora.aca.application.ActualizarCupoService;
import ec.edu.mentora.aca.application.CerrarGrupoService;
import ec.edu.mentora.aca.application.ConsultarGruposService;
import ec.edu.mentora.aca.application.CrearGrupoService;
import ec.edu.mentora.aca.application.ValidarCreacionGrupoService;
import ec.edu.mentora.aca.application.port.in.AbrirGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarCursoActivoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ValidarCreacionGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.id.IdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionCrearGrupo {
  @Bean
  CrearGrupoUseCase crearGrupo(
      ParaleloGrupoRepositoryPort grupos,
      ValidarCreacionGrupoUseCase validador,
      IdGenerator ids,
      EventosAcademicosPort eventos) {
    return new CrearGrupoService(grupos, validador, ids, eventos);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionValidarCreacionGrupo {
  @Bean
  ValidarCreacionGrupoUseCase validarCreacionGrupo(
      PeriodoAcademicoRepositoryPort periodos, ConsultarCursoActivoUseCase cursos) {
    return new ValidarCreacionGrupoService(periodos, cursos);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionConsultarGrupos {
  @Bean
  ConsultarGruposUseCase consultarGrupos(
      ParaleloGrupoRepositoryPort grupos, PeriodoAcademicoRepositoryPort periodos) {
    return new ConsultarGruposService(grupos, periodos);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionActualizarCupo {
  @Bean
  ActualizarCupoUseCase actualizarCupo(
      ParaleloGrupoRepositoryPort grupos,
      PeriodoAcademicoRepositoryPort periodos,
      EventosAcademicosPort eventos) {
    return new ActualizarCupoService(grupos, periodos, eventos);
  }

  @Bean
  AbrirGrupoUseCase abrirGrupo(
      PeriodoAcademicoRepositoryPort periodos,
      ParaleloGrupoRepositoryPort grupos,
      ConsultarCursoActivoUseCase cursos) {
    return new AbrirGrupoService(periodos, grupos, cursos);
  }

  @Bean
  CerrarGrupoUseCase cerrarGrupo(
      PeriodoAcademicoRepositoryPort periodos, ParaleloGrupoRepositoryPort grupos) {
    return new CerrarGrupoService(periodos, grupos);
  }
}
