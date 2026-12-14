package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.PostgresGrpcPrueba;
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
import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.MetadataUtils;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(initializers = PostgresGrpcPrueba.class)
abstract class BaseGrpcPostgresIT {
  private static final Metadata.Key<String> AUTH =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
  @Autowired private ApplicationContext contexto;
  private static final SecureRandom ALEATORIO = new SecureRandom();
  private @Nullable Server server;
  private @Nullable ManagedChannel canal;
  private String tokenA = "";
  private String tokenB = "";

  @BeforeEach
  void iniciar(@TempDir Path temp) throws Exception {
    tokenA = UUID.randomUUID().toString();
    tokenB = UUID.randomUUID().toString();
    UUID tenantA = UUID.randomUUID();
    UUID tenantB = UUID.randomUUID();
    var seguridad = seguridad(tenantA, tenantB, temp);
    var archivos = CertificadoGrpcPrueba.generarCertificado(temp);
    Server iniciado =
        NettyServerBuilder.forAddress(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
            .useTransportSecurity(archivos.certificado().toFile(), archivos.clave().toFile())
            .addService(ServerInterceptors.intercept(servicio(), seguridad))
            .build()
            .start();
    server = iniciado;
    canal =
        NettyChannelBuilder.forAddress(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), iniciado.getPort()))
            .overrideAuthority("localhost")
            .sslContext(
                GrpcSslContexts.forClient().trustManager(archivos.certificado().toFile()).build())
            .build();
  }

  InterceptorAcademicoGrpc seguridad(UUID tenantA, UUID tenantB, Path temp) throws Exception {
    return new InterceptorAcademicoGrpc(
        (metodo, metadata) -> {
          boolean conocido =
              AcademicServiceGrpc.getServiceDescriptor().getMethods().stream()
                  .anyMatch(descriptor -> descriptor.getFullMethodName().equals(metodo));
          if (!conocido) {
            throw Status.PERMISSION_DENIED.asRuntimeException();
          }
          String token = metadata.get(AUTH);
          if (tokenA.equals(token)) {
            return tenantA;
          }
          if (tokenB.equals(token)) {
            if (metodo.endsWith("/CreatePeriod")) {
              throw Status.PERMISSION_DENIED.asRuntimeException();
            }
            return tenantB;
          }
          throw Status.UNAUTHENTICATED.asRuntimeException();
        });
  }

  @AfterEach
  void detener() throws Exception {
    if (canal != null) {
      canal.shutdownNow();
      assertThat(canal.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
    if (server != null) {
      server.shutdownNow();
      assertThat(server.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  AcademicServiceGrpc.AcademicServiceBlockingStub clienteA() {
    return cliente(tokenA);
  }

  AcademicServiceGrpc.AcademicServiceBlockingStub clienteB() {
    return cliente(tokenB);
  }

  final int puertoServidor() {
    return java.util.Objects.requireNonNull(server).getPort();
  }

  final AcademicServiceGrpc.AcademicServiceBlockingStub cliente(String token) {
    Metadata metadata = new Metadata();
    metadata.put(AUTH, token);
    return AcademicServiceGrpc.newBlockingStub(java.util.Objects.requireNonNull(canal))
        .withDeadlineAfter(15, TimeUnit.SECONDS)
        .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
  }

  private GruposGrpc servicio() {
    var periodos =
        new PeriodosGrpc.Puertos(
            bean(CrearPeriodoUseCase.class),
            bean(ConsultarPeriodosUseCase.class),
            bean(ActualizarPeriodoUseCase.class),
            bean(ActivarPeriodoUseCase.class),
            bean(CerrarPeriodoUseCase.class),
            bean(AnularPeriodoUseCase.class));
    var niveles =
        new NivelesGrpc.PuertosNivel(
            bean(CrearNivelUseCase.class),
            bean(ConsultarNivelesUseCase.class),
            bean(ActualizarNivelUseCase.class));
    var cursos =
        new CursosGrpc.PuertosCurso(
            bean(CrearCursoUseCase.class),
            bean(ConsultarCursosUseCase.class),
            bean(ActualizarCursoUseCase.class));
    var grupos =
        new GruposGrpc.PuertosGrupo(
            bean(CrearGrupoUseCase.class),
            bean(ConsultarGruposUseCase.class),
            bean(ActualizarCupoUseCase.class),
            bean(AbrirGrupoUseCase.class),
            bean(CerrarGrupoUseCase.class),
            bean(ConsultarEstructuraAcademicaUseCase.class));
    byte[] clave = new byte[32];
    ALEATORIO.nextBytes(clave);
    return new GruposGrpc(
        new CursoresHmacAcademicos(clave),
        new GruposGrpc.Catalogo(periodos, niveles, cursos, grupos));
  }

  private <T> T bean(Class<T> tipo) {
    return contexto.getBean(tipo);
  }
}
