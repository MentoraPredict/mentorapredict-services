package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.RecursoAcademicoNoEncontradoException;
import ec.edu.mentora.aca.application.VersionPeriodoObsoletaException;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.aca.infrastructure.PeriodoAcademicoJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.aopalliance.intercept.MethodInterceptor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@ContextConfiguration(initializers = PostgresPorRoles.class)
@Import(PeriodoConcurrenteIT.Configuracion.class)
class PeriodoConcurrenteIT {
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private ActualizarPeriodoUseCase editar;
  @Autowired private Sincronizador sincronizador;

  @Test
  void activarConLecturaAnteriorConservaEdicionConfirmada() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(tenant, () -> periodos.guardar(DatosPeriodo.periodo(periodo)));
    sincronizador.pausarLectura = true;
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<PeriodoAcademico> resultado =
          ejecutor.submit(() -> enTenantValor(tenant, () -> activar.activar(periodo, 0)));
      assertThat(sincronizador.leido.await(10, TimeUnit.SECONDS)).isTrue();
      enTenant(
          tenant,
          () ->
              editar.actualizar(
                  new ActualizarPeriodoCommand(
                      periodo,
                      "2026-A",
                      "Editado",
                      LocalDate.parse("2026-09-01"),
                      LocalDate.parse("2027-06-30"),
                      0)));
      sincronizador.continuar.countDown();
      assertThatThrownBy(() -> resultado.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .hasCauseInstanceOf(ec.edu.mentora.aca.application.VersionPeriodoObsoletaException.class);
      enTenant(
          tenant,
          () -> {
            assertThat(periodos.buscar(periodo).orElseThrow().nombre()).isEqualTo("Editado");
            assertThat(activar.activar(periodo, 1).nombre()).isEqualTo("Editado");
          });
    } finally {
      sincronizador.continuar.countDown();
      sincronizador.pausarLectura = false;
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void activacionesConcurrentesTraducenColisionRealDelIndice() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID primero = UUID.randomUUID();
    UUID segundo = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          periodos.guardar(DatosPeriodo.periodo(primero));
          var original = DatosPeriodo.periodo(segundo);
          periodos.guardar(
              new PeriodoAcademico(
                  segundo,
                  new CodigoInstitucional("OTRO"),
                  original.nombre(),
                  original.fechaInicio(),
                  original.fechaFin(),
                  original.estado(),
                  0));
        });
    sincronizador.barrera = new CyclicBarrier(2);
    ExecutorService ejecutor = Executors.newFixedThreadPool(2);
    try {
      Future<PeriodoAcademico> a =
          ejecutor.submit(() -> enTenantValor(tenant, () -> activar.activar(primero, 0)));
      Future<PeriodoAcademico> b =
          ejecutor.submit(() -> enTenantValor(tenant, () -> activar.activar(segundo, 0)));
      boolean aCorrecto = resultado(a);
      boolean bCorrecto = resultado(b);
      assertThat(aCorrecto ^ bCorrecto).isTrue();
    } finally {
      sincronizador.barrera = null;
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void edicionesConMismaVersionRechazanUnaYNoExponenOtroTenant() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(tenant, () -> periodos.guardar(DatosPeriodo.periodo(periodo)));
    sincronizador.barreraLectura = new CyclicBarrier(2);
    ExecutorService ejecutor = Executors.newFixedThreadPool(2);
    try {
      Future<PeriodoAcademico> a =
          ejecutor.submit(
              () -> enTenantValor(tenant, () -> editar.actualizar(comando(periodo, "Primero", 0))));
      Future<PeriodoAcademico> b =
          ejecutor.submit(
              () -> enTenantValor(tenant, () -> editar.actualizar(comando(periodo, "Segundo", 0))));
      boolean primero = resultado(a);
      boolean segundo = resultado(b);
      assertThat(primero ^ segundo).isTrue();
      sincronizador.barreraLectura = null;
      enTenant(
          tenant,
          () -> {
            assertThat(periodos.buscar(periodo).orElseThrow().version()).isEqualTo(1);
            assertThatThrownBy(() -> editar.actualizar(comando(periodo, "Obsoleto", 0)))
                .isInstanceOf(VersionPeriodoObsoletaException.class);
          });
      enTenant(
          UUID.randomUUID(),
          () ->
              assertThatThrownBy(() -> editar.actualizar(comando(periodo, "Ajeno", 1)))
                  .isInstanceOf(RecursoAcademicoNoEncontradoException.class));
    } finally {
      sincronizador.barreraLectura = null;
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private static ActualizarPeriodoCommand comando(UUID id, String nombre, long version) {
    return new ActualizarPeriodoCommand(
        id,
        "2026-A",
        nombre,
        LocalDate.parse("2026-09-01"),
        LocalDate.parse("2027-06-30"),
        version);
  }

  private static boolean resultado(Future<PeriodoAcademico> futuro) throws Exception {
    try {
      futuro.get(10, TimeUnit.SECONDS);
      return true;
    } catch (ExecutionException ex) {
      assertThat(ex.getCause()).isInstanceOf(ConflictoAcademicoException.class);
      return false;
    }
  }

  private static void enTenant(UUID tenant, Runnable trabajo) {
    TenantContext.set(tenant);
    try {
      trabajo.run();
    } finally {
      TenantContext.clear();
    }
  }

  private static <T> T enTenantValor(UUID tenant, java.util.concurrent.Callable<T> trabajo)
      throws Exception {
    TenantContext.set(tenant);
    try {
      return trabajo.call();
    } finally {
      TenantContext.clear();
    }
  }

  static class Sincronizador {
    private volatile boolean pausarLectura;
    private volatile @Nullable CyclicBarrier barrera;
    private volatile @Nullable CyclicBarrier barreraLectura;
    private final CountDownLatch leido = new CountDownLatch(1);
    private final CountDownLatch continuar = new CountDownLatch(1);
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Configuracion {
    @Bean
    Sincronizador sincronizadorPeriodo() {
      return new Sincronizador();
    }

    @Bean
    @Primary
    PeriodoAcademicoRepositoryPort periodoInstrumentado(
        PeriodoAcademicoJdbcAdapter original, Sincronizador sincronizador) {
      ProxyFactory factory = new ProxyFactory(original);
      factory.setInterfaces(PeriodoAcademicoRepositoryPort.class);
      factory.addAdvice(
          (MethodInterceptor)
              invocacion -> {
                Object resultado = invocacion.proceed();
                String metodo = invocacion.getMethod().getName();
                if (metodo.equals("buscar") && sincronizador.pausarLectura) {
                  sincronizador.pausarLectura = false;
                  sincronizador.leido.countDown();
                  if (!sincronizador.continuar.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting for edit");
                  }
                }
                CyclicBarrier barrera = sincronizador.barrera;
                if (metodo.equals("listar") && barrera != null) {
                  barrera.await(10, TimeUnit.SECONDS);
                }
                CyclicBarrier lectura = sincronizador.barreraLectura;
                if (metodo.equals("buscar") && lectura != null) {
                  lectura.await(10, TimeUnit.SECONDS);
                  sincronizador.barreraLectura = null;
                }
                return resultado;
              });
      return (PeriodoAcademicoRepositoryPort) factory.getProxy();
    }
  }
}
