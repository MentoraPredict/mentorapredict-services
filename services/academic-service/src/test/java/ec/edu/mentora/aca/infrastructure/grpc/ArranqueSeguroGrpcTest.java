package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ArranqueSeguroGrpcTest {
  @Test
  void listenerDeshabilitadoNoCreaBeansDeRed() {
    new ApplicationContextRunner()
        .withUserConfiguration(
            ConfiguracionGrpcAcademico.class, ConfiguracionSeguridadAcademica.class)
        .run(
            contexto -> {
              assertThat(contexto).hasNotFailed();
              assertThat(contexto).doesNotHaveBean(io.grpc.Server.class);
            });
  }

  @Test
  void activacionSinDependenciasFallaCerrada() {
    new ApplicationContextRunner()
        .withPropertyValues("aca.grpc.enabled=true")
        .withUserConfiguration(
            ConfiguracionGrpcAcademico.class, ConfiguracionSeguridadAcademica.class)
        .run(contexto -> assertThat(contexto).hasFailed());
  }

  @Test
  void rechazaListenerYEmisorInseguros() {
    var grpc = new ConfiguracionGrpcAcademico();
    assertThatThrownBy(() -> grpc.listener("localhost", 0, "cert", "key"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> grpc.listener("localhost", 9091, "", "key"))
        .isInstanceOf(IllegalArgumentException.class);
    var seguridad = new ConfiguracionSeguridadAcademica();
    assertThatThrownBy(
            () ->
                seguridad.decoderAcademico("http://localhost", "https://example.test/jwks", "aca"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> seguridad.decoderAcademico("https://example.test", "http://localhost", "aca"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> seguridad.cursoresAcademicosGrpc(""))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
