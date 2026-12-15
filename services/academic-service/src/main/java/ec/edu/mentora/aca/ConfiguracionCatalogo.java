package ec.edu.mentora.aca;

import ec.edu.mentora.aca.application.ActualizarCursoService;
import ec.edu.mentora.aca.application.ActualizarNivelService;
import ec.edu.mentora.aca.application.ConsultarCursoActivoService;
import ec.edu.mentora.aca.application.ConsultarCursosService;
import ec.edu.mentora.aca.application.ConsultarNivelesService;
import ec.edu.mentora.aca.application.CrearCursoService;
import ec.edu.mentora.aca.application.CrearNivelService;
import ec.edu.mentora.aca.application.ValidarNivelActivoService;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarCursoActivoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearNivelUseCase;
import ec.edu.mentora.aca.application.port.in.ValidarNivelActivoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.platform.id.IdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionCrearNivel {
  @Bean
  CrearNivelUseCase crearNivel(NivelEducativoRepositoryPort niveles, IdGenerator ids) {
    return new CrearNivelService(niveles, ids);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionConsultarNiveles {
  @Bean
  ConsultarNivelesUseCase consultarNiveles(NivelEducativoRepositoryPort niveles) {
    return new ConsultarNivelesService(niveles);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionActualizarNivel {
  @Bean
  ActualizarNivelUseCase actualizarNivel(
      NivelEducativoRepositoryPort niveles, GradoCursoRepositoryPort cursos) {
    return new ActualizarNivelService(niveles, cursos);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionCrearCurso {
  @Bean
  CrearCursoUseCase crearCurso(
      ValidarNivelActivoUseCase validador, GradoCursoRepositoryPort cursos, IdGenerator ids) {
    return new CrearCursoService(validador, cursos, ids);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionValidarNivelActivo {
  @Bean
  ValidarNivelActivoUseCase validarNivelActivo(NivelEducativoRepositoryPort niveles) {
    return new ValidarNivelActivoService(niveles);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionConsultarCursos {
  @Bean
  ConsultarCursosUseCase consultarCursos(
      GradoCursoRepositoryPort cursos, NivelEducativoRepositoryPort niveles) {
    return new ConsultarCursosService(cursos, niveles);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionConsultarCursoActivo {
  @Bean
  ConsultarCursoActivoUseCase consultarCursoActivo(
      GradoCursoRepositoryPort cursos, NivelEducativoRepositoryPort niveles) {
    return new ConsultarCursoActivoService(cursos, niveles);
  }
}

@Configuration(proxyBeanMethods = false)
@Profile("!test")
class ConfiguracionActualizarCurso {
  @Bean
  ActualizarCursoUseCase actualizarCurso(
      GradoCursoRepositoryPort cursos,
      NivelEducativoRepositoryPort niveles,
      ParaleloGrupoRepositoryPort grupos) {
    return new ActualizarCursoService(cursos, niveles, grupos);
  }
}
