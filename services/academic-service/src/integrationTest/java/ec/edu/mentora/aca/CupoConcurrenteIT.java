package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.DatosParaleloGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.infrastructure.ParaleloGrupoJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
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
@Import(CupoConcurrenteIT.Configuracion.class)
class CupoConcurrenteIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ParaleloGrupoRepositoryPort grupos;
  @Autowired private ActualizarCupoUseCase actualizar;
  @Autowired private Sincronizador sincronizador;

  @Test
  void dosActualizacionesConLaMismaVersionSoloPermitenUna() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    UUID grupo = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          periodos.guardar(DatosPeriodo.periodo(periodo));
          grupos.guardar(
              ParaleloGrupo.planificado(grupo, periodo, curso, new DatosParaleloGrupo("A", 30)));
        });
    CountDownLatch listos = new CountDownLatch(2);
    CountDownLatch empezar = new CountDownLatch(1);
    ExecutorService ejecutor = Executors.newFixedThreadPool(2);
    try {
      sincronizador.barrera = new CyclicBarrier(2);
      Future<Boolean> primero =
          ejecutor.submit(() -> intentar(tenant, grupo, 35, new Inicio(listos, empezar)));
      Future<Boolean> segundo =
          ejecutor.submit(() -> intentar(tenant, grupo, 40, new Inicio(listos, empezar)));
      assertThat(listos.await(10, TimeUnit.SECONDS)).isTrue();
      empezar.countDown();
      assertThat(primero.get(10, TimeUnit.SECONDS) ^ segundo.get(10, TimeUnit.SECONDS)).isTrue();
      sincronizador.barrera = null;
      comprobarResultado(tenant, grupo);
    } finally {
      sincronizador.barrera = null;
      empezar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void comprobarResultado(UUID tenant, UUID grupo) {
    enTenant(
        tenant,
        () -> {
          var resultado = grupos.buscar(grupo).orElseThrow();
          assertThat(resultado.version()).isEqualTo(1);
          assertThat(resultado.cupo().capacidad()).isIn(35, 40);
        });
  }

  private record Inicio(CountDownLatch listos, CountDownLatch empezar) {}

  private boolean intentar(UUID tenant, UUID grupo, int capacidad, Inicio inicio)
      throws InterruptedException {
    TenantContext.set(tenant);
    try {
      inicio.listos().countDown();
      if (!inicio.empezar().await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("Timed out waiting for start");
      }
      try {
        actualizar.actualizar(new ActualizarCupoCommand(grupo, capacidad, 0));
        return true;
      } catch (ConflictoAcademicoException ex) {
        return false;
      }
    } finally {
      TenantContext.clear();
    }
  }

  private static void enTenant(UUID tenant, Runnable tarea) {
    TenantContext.set(tenant);
    try {
      tarea.run();
    } finally {
      TenantContext.clear();
    }
  }

  static class Sincronizador {
    private volatile @Nullable CyclicBarrier barrera;
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Configuracion {
    @Bean
    Sincronizador sincronizadorCupo() {
      return new Sincronizador();
    }

    @Bean
    @Primary
    ParaleloGrupoRepositoryPort gruposInstrumentados(
        ParaleloGrupoJdbcAdapter original, Sincronizador sincronizador) {
      ProxyFactory factory = new ProxyFactory(original);
      factory.setInterfaces(ParaleloGrupoRepositoryPort.class);
      factory.addAdvice(
          (MethodInterceptor)
              llamada -> {
                Object resultado = llamada.proceed();
                CyclicBarrier barrera = sincronizador.barrera;
                if (llamada.getMethod().getName().equals("buscar") && barrera != null) {
                  barrera.await(10, TimeUnit.SECONDS);
                }
                return resultado;
              });
      return (ParaleloGrupoRepositoryPort) factory.getProxy();
    }
  }
}
