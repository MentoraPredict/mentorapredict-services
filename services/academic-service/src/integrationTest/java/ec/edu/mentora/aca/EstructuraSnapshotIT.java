package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.EstructuraAcademicaExcedeLimiteException;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.infrastructure.PeriodoAcademicoJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest(
    properties = {"spring.datasource.hikari.maximum-pool-size=4", "aca.estructura.max-registros=3"})
@ContextConfiguration(initializers = PostgresPorRoles.class)
@Import(EstructuraSnapshotIT.Configuracion.class)
class EstructuraSnapshotIT {
  @Autowired private ConsultarEstructuraAcademicaUseCase estructura;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private Puerta puerta;

  @Test
  void estructuraMantieneInstantaneaAnteEscrituraConfirmada() throws Exception {
    UUID tenant = UUID.randomUUID();
    enTenant(tenant, () -> periodos.guardar(DatosPeriodo.periodo(UUID.randomUUID())));
    puerta.activa = true;
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      var consulta =
          ejecutor.submit(
              () -> {
                TenantContext.set(tenant);
                try {
                  return estructura.consultar();
                } finally {
                  TenantContext.clear();
                }
              });
      assertThat(puerta.leido.await(10, TimeUnit.SECONDS)).isTrue();
      enTenant(tenant, () -> niveles.guardar(DatosCatalogo.nivel(UUID.randomUUID())));
      puerta.continuar.countDown();
      var resultado = consulta.get(10, TimeUnit.SECONDS);
      assertThat(resultado.periodos()).hasSize(1);
      assertThat(resultado.niveles()).isEmpty();
      enTenant(tenant, () -> assertThat(estructura.consultar().niveles()).hasSize(1));
    } finally {
      puerta.continuar.countDown();
      puerta.activa = false;
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void limiteTotalSeRechazaSinDevolverEstructuraParcial() {
    UUID tenant = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          periodos.guardar(DatosPeriodo.periodo(UUID.randomUUID()));
          niveles.guardar(DatosCatalogo.nivel(UUID.randomUUID()));
          // Same tenant, distinct institutional code/order.
          niveles.guardar(
              ec.edu.mentora.aca.domain.NivelEducativo.activo(
                  UUID.randomUUID(), "N2", "Nivel 2", 2));
          assertThat(estructura.consultar().niveles()).hasSize(2);
          niveles.guardar(
              ec.edu.mentora.aca.domain.NivelEducativo.activo(
                  UUID.randomUUID(), "N3", "Nivel 3", 3));
          assertThatThrownBy(estructura::consultar)
              .isInstanceOf(EstructuraAcademicaExcedeLimiteException.class);
        });
  }

  private static void enTenant(UUID tenant, Runnable trabajo) {
    TenantContext.set(tenant);
    try {
      trabajo.run();
    } finally {
      TenantContext.clear();
    }
  }

  static class Puerta {
    private volatile boolean activa;
    private final CountDownLatch leido = new CountDownLatch(1);
    private final CountDownLatch continuar = new CountDownLatch(1);
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Configuracion {
    @Bean
    Puerta puertaSnapshot() {
      return new Puerta();
    }

    @Bean
    @Primary
    PeriodoAcademicoRepositoryPort periodoInstrumentado(
        PeriodoAcademicoJdbcAdapter original, Puerta puerta) {
      ProxyFactory factory = new ProxyFactory(original);
      factory.setInterfaces(PeriodoAcademicoRepositoryPort.class);
      factory.addAdvice(
          (MethodInterceptor)
              llamada -> {
                Object resultado = llamada.proceed();
                if (llamada.getMethod().getName().equals("pagina") && puerta.activa) {
                  puerta.activa = false;
                  puerta.leido.countDown();
                  if (!puerta.continuar.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timeout");
                  }
                }
                return resultado;
              });
      return (PeriodoAcademicoRepositoryPort) factory.getProxy();
    }
  }
}
