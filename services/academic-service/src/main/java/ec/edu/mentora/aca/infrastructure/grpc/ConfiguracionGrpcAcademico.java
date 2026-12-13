package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.AbrirGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.AnularPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearNivelUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.protobuf.services.HealthStatusManager;
import java.io.File;
import java.net.InetSocketAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Disabled by default. Enabling requires platform security and protected cursor beans. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "aca.grpc.enabled", havingValue = "true")
class ConfiguracionGrpcAcademico {
  record PeriodoLectura(
      CrearPeriodoUseCase crear,
      ConsultarPeriodosUseCase consultar,
      ActualizarPeriodoUseCase actualizar) {}

  record PeriodoTransiciones(
      ActivarPeriodoUseCase activar, CerrarPeriodoUseCase cerrar, AnularPeriodoUseCase anular) {}

  @Bean
  PeriodoLectura periodoLectura(
      CrearPeriodoUseCase crear,
      ConsultarPeriodosUseCase consultar,
      ActualizarPeriodoUseCase actualizar) {
    return new PeriodoLectura(crear, consultar, actualizar);
  }

  @Bean
  PeriodoTransiciones periodoTransiciones(
      ActivarPeriodoUseCase activar, CerrarPeriodoUseCase cerrar, AnularPeriodoUseCase anular) {
    return new PeriodoTransiciones(activar, cerrar, anular);
  }

  @Bean
  PeriodosGrpc.Puertos periodosGrpc(PeriodoLectura lectura, PeriodoTransiciones transiciones) {
    return new PeriodosGrpc.Puertos(
        lectura.crear(),
        lectura.consultar(),
        lectura.actualizar(),
        transiciones.activar(),
        transiciones.cerrar(),
        transiciones.anular());
  }

  @Bean
  NivelesGrpc.PuertosNivel nivelesGrpc(
      CrearNivelUseCase crear,
      ConsultarNivelesUseCase consultar,
      ActualizarNivelUseCase actualizar) {
    return new NivelesGrpc.PuertosNivel(crear, consultar, actualizar);
  }

  @Bean
  CursosGrpc.PuertosCurso cursosGrpc(
      CrearCursoUseCase crear,
      ConsultarCursosUseCase consultar,
      ActualizarCursoUseCase actualizar) {
    return new CursosGrpc.PuertosCurso(crear, consultar, actualizar);
  }

  record GrupoLectura(
      CrearGrupoUseCase crear, ConsultarGruposUseCase consultar, ActualizarCupoUseCase capacidad) {}

  record GrupoTransiciones(
      AbrirGrupoUseCase abrir,
      CerrarGrupoUseCase cerrar,
      ConsultarEstructuraAcademicaUseCase estructura) {}

  @Bean
  GrupoLectura grupoLectura(
      CrearGrupoUseCase crear, ConsultarGruposUseCase consultar, ActualizarCupoUseCase capacidad) {
    return new GrupoLectura(crear, consultar, capacidad);
  }

  @Bean
  GrupoTransiciones grupoTransiciones(
      AbrirGrupoUseCase abrir,
      CerrarGrupoUseCase cerrar,
      ConsultarEstructuraAcademicaUseCase estructura) {
    return new GrupoTransiciones(abrir, cerrar, estructura);
  }

  @Bean
  GruposGrpc.PuertosGrupo gruposGrpc(GrupoLectura lectura, GrupoTransiciones transiciones) {
    return new GruposGrpc.PuertosGrupo(
        lectura.crear(),
        lectura.consultar(),
        lectura.capacidad(),
        transiciones.abrir(),
        transiciones.cerrar(),
        transiciones.estructura());
  }

  @Bean
  GruposGrpc.Catalogo puertosGrpc(
      PeriodosGrpc.Puertos periodos,
      NivelesGrpc.PuertosNivel niveles,
      CursosGrpc.PuertosCurso cursos,
      GruposGrpc.PuertosGrupo grupos) {
    return new GruposGrpc.Catalogo(periodos, niveles, cursos, grupos);
  }

  @Bean
  GruposGrpc academicGrpcService(CursoresAcademicosGrpc cursores, GruposGrpc.Catalogo catalogo) {
    return new GruposGrpc(cursores, catalogo);
  }

  @Bean
  HealthStatusManager academicGrpcHealth() {
    HealthStatusManager health = new HealthStatusManager();
    health.setStatus("", ServingStatus.SERVING);
    health.setStatus("mentora.academic.v1.AcademicService", ServingStatus.SERVING);
    return health;
  }

  record Listener(String host, int port, String certificado, String clave) {}

  @Bean
  Listener listener(
      @Value("${aca.grpc.host:127.0.0.1}") String host,
      @Value("${aca.grpc.port:9091}") int port,
      @Value("${aca.grpc.tls.certificate}") String certificado,
      @Value("${aca.grpc.tls.private-key}") String clave) {
    if (certificado.isBlank() || clave.isBlank() || port < 1 || port > 65535) {
      throw new IllegalArgumentException("Invalid gRPC listener configuration");
    }
    return new Listener(host, port, certificado, clave);
  }

  @Bean(destroyMethod = "")
  Server academicGrpcServer(
      GruposGrpc service,
      SeguridadAcademicaGrpc seguridad,
      HealthStatusManager health,
      Listener listener) {
    var interceptor = new InterceptorAcademicoGrpc(seguridad);
    return NettyServerBuilder.forAddress(new InetSocketAddress(listener.host(), listener.port()))
        .useTransportSecurity(new File(listener.certificado()), new File(listener.clave()))
        .addService(ServerInterceptors.intercept(service, interceptor))
        .addService(ServerInterceptors.intercept(health.getHealthService(), interceptor))
        .build();
  }

  @Bean
  CicloGrpcAcademico academicGrpcLifecycle(
      Server academicGrpcServer, HealthStatusManager academicGrpcHealth) {
    return new CicloGrpcAcademico(academicGrpcServer, academicGrpcHealth);
  }
}
