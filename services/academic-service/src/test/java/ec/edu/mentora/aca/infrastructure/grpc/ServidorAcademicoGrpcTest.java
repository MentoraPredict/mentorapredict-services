package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.ListPeriodsRequest;
import ec.edu.mentora.platform.tenant.TenantContext;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.MetadataUtils;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ServidorAcademicoGrpcTest {
  @Test
  void llamadasRealesExigenIdentidadYPropaganTenant() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID id = UUID.randomUUID();
    var consultar = mock(ConsultarPeriodosUseCase.class);
    prepararConsulta(consultar, tenant, id);
    var servicio = servicio(consultar);
    var key = Metadata.Key.of("test-auth", Metadata.ASCII_STRING_MARSHALLER);
    var interceptor =
        new InterceptorAcademicoGrpc(
            (metodo, metadata) -> {
              if (!"permitido".equals(metadata.get(key))) {
                throw Status.UNAUTHENTICATED.asRuntimeException();
              }
              return tenant;
            });
    Server server =
        NettyServerBuilder.forAddress(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
            .addService(ServerInterceptors.intercept(servicio, interceptor))
            .build()
            .start();
    ManagedChannel canal =
        NettyChannelBuilder.forAddress(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), server.getPort()))
            .usePlaintext()
            .build();
    try {
      comprobarLlamadas(canal, key, id);
    } finally {
      canal.shutdownNow();
      server.shutdownNow();
      assertThat(canal.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
      assertThat(server.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  private static void prepararConsulta(ConsultarPeriodosUseCase consultar, UUID tenant, UUID id) {
    when(consultar.consultar(any()))
        .thenAnswer(
            invocacion -> {
              assertThat(TenantContext.require()).isEqualTo(tenant);
              return new PeriodoAcademico(
                  id,
                  new CodigoInstitucional("A"),
                  "Periodo",
                  LocalDate.parse("2027-01-01"),
                  LocalDate.parse("2027-12-31"),
                  EstadoPeriodoAcademico.PLANIFICADO,
                  0);
            });
  }

  private static void comprobarLlamadas(ManagedChannel canal, Metadata.Key<String> key, UUID id) {
    var sinCredenciales =
        AcademicServiceGrpc.newBlockingStub(canal).withDeadlineAfter(5, TimeUnit.SECONDS);
    var solicitud = IdRequest.newBuilder().setId(id.toString()).build();
    assertThatThrownBy(() -> sinCredenciales.getPeriod(solicitud))
        .isInstanceOf(StatusRuntimeException.class)
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
    Metadata credenciales = new Metadata();
    credenciales.put(key, "permitido");
    var cliente =
        sinCredenciales.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(credenciales));
    assertThat(cliente.getPeriod(solicitud).getId()).isEqualTo(id.toString());
    assertThatThrownBy(() -> cliente.getPeriod(IdRequest.newBuilder().setId("mal").build()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.INVALID_ARGUMENT));
    assertThatThrownBy(
            () -> cliente.listPeriods(ListPeriodsRequest.newBuilder().setPageSize(201).build()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.INVALID_ARGUMENT));
  }

  private static GruposGrpc servicio(ConsultarPeriodosUseCase consultar) {
    var periodos =
        new PeriodosGrpc.Puertos(
            mock(CrearPeriodoUseCase.class),
            consultar,
            mock(ActualizarPeriodoUseCase.class),
            mock(ActivarPeriodoUseCase.class),
            mock(CerrarPeriodoUseCase.class),
            mock(AnularPeriodoUseCase.class));
    var niveles =
        new NivelesGrpc.PuertosNivel(
            mock(CrearNivelUseCase.class),
            mock(ConsultarNivelesUseCase.class),
            mock(ActualizarNivelUseCase.class));
    var cursos =
        new CursosGrpc.PuertosCurso(
            mock(CrearCursoUseCase.class),
            mock(ConsultarCursosUseCase.class),
            mock(ActualizarCursoUseCase.class));
    var grupos =
        new GruposGrpc.PuertosGrupo(
            mock(CrearGrupoUseCase.class),
            mock(ConsultarGruposUseCase.class),
            mock(ActualizarCupoUseCase.class),
            mock(AbrirGrupoUseCase.class),
            mock(CerrarGrupoUseCase.class),
            mock(ConsultarEstructuraAcademicaUseCase.class));
    return new GruposGrpc(
        mock(CursoresAcademicosGrpc.class),
        new GruposGrpc.Catalogo(periodos, niveles, cursos, grupos));
  }
}
