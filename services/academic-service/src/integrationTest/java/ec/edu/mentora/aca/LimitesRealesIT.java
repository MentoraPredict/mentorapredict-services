package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.in.CrearCursoCommand;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.aca.infrastructure.GradoCursoJdbcAdapter;
import ec.edu.mentora.aca.infrastructure.ParaleloGrupoJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@ContextConfiguration(initializers = PostgresPorRoles.class)
@Import(LimitesRealesIT.Configuracion.class)
class LimitesRealesIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private CrearCursoUseCase crearCurso;
  @Autowired private ActualizarCursoUseCase actualizarCurso;
  @Autowired private ActualizarNivelUseCase actualizarNivel;
  @Autowired private CrearGrupoUseCase crearGrupo;
  @Autowired private TransactionTemplate tx;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Puerta puerta;

  @Test
  void serviciosAbrenTransaccionPropiaYRetienenNivelHastaEscritura() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          periodos.guardar(DatosPeriodo.periodo(periodo));
        });
    comprobarBloqueo(
        tenant,
        "curso:guardar",
        () -> crearCurso.crear(new CrearCursoCommand(nivel, "NUEVO", "Nuevo", 2)),
        () -> desactivar(nivel));
    comprobarBloqueo(
        tenant,
        "curso:actualizar",
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    curso, nivel, "OCTAVO", "Editado", 1, EstadoCurso.ACTIVO)),
        () -> desactivar(nivel));
    comprobarBloqueo(
        tenant,
        "grupo:guardar",
        () -> crearGrupo.crear(new CrearGrupoCommand(periodo, curso, "A", 30)),
        () -> desactivar(nivel));
    enTenant(
        tenant,
        () ->
            assertThatThrownBy(() -> desactivar(nivel))
                .isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void grupoDetectaCambioDeNivelEntreLecturaInicialYBloqueo() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID anterior = UUID.randomUUID();
    UUID nuevo = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    prepararNiveles(tenant, anterior, nuevo);
    enTenant(
        tenant,
        () -> {
          cursos.guardar(DatosCatalogo.curso(curso, anterior));
          periodos.guardar(DatosPeriodo.periodo(periodo));
        });
    puerta.activar("curso:buscar");
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<?> grupo =
          ejecutor.submit(
              () ->
                  enTenant(
                      tenant,
                      () -> crearGrupo.crear(new CrearGrupoCommand(periodo, curso, "A", 30))));
      assertThat(puerta.alcanzado.await(10, TimeUnit.SECONDS)).isTrue();
      enTenant(
          tenant,
          () ->
              actualizarCurso.actualizar(
                  new ActualizarCursoCommand(
                      curso, nuevo, "OCTAVO", "Octavo", 1, EstadoCurso.ACTIVO)));
      puerta.liberar.countDown();
      assertThatThrownBy(() -> grupo.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .hasCauseInstanceOf(ConflictoAcademicoException.class);
      comprobarNivel(tenant, curso, nuevo);
    } finally {
      puerta.liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void actualizarCursoRechazaNivelDesactivadoAntesDeValidarlo() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          actualizarCurso.actualizar(
              new ActualizarCursoCommand(
                  curso, nivel, "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO));
        });
    puerta.activar("curso:buscar");
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<?> futuro =
          ejecutor.submit(
              () ->
                  enTenant(
                      tenant,
                      () ->
                          actualizarCurso.actualizar(
                              new ActualizarCursoCommand(
                                  curso, nivel, "OCTAVO", "Editado", 1, EstadoCurso.ACTIVO))));
      assertThat(puerta.alcanzado.await(10, TimeUnit.SECONDS)).isTrue();
      enTenant(tenant, () -> desactivar(nivel));
      puerta.liberar.countDown();
      assertThatThrownBy(() -> futuro.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .hasCauseInstanceOf(ConflictoAcademicoException.class);
    } finally {
      puerta.liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void comprobarNivel(UUID tenant, UUID curso, UUID nivel) {
    enTenant(
        tenant,
        () -> assertThat(cursos.buscar(curso).orElseThrow().nivelEducativoId()).isEqualTo(nivel));
  }

  private void prepararNiveles(UUID tenant, UUID anterior, UUID nuevo) {
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(anterior));
          niveles.guardar(
              new NivelEducativo(
                  nuevo, new CodigoInstitucional("OTRO"), "Otro", 2, EstadoNivelEducativo.ACTIVO));
        });
  }

  @Test
  void grupoPrimeroImpideCambiarNivelHastaCommit() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID anterior = UUID.randomUUID();
    UUID nuevo = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    prepararNiveles(tenant, anterior, nuevo);
    enTenant(
        tenant,
        () -> {
          cursos.guardar(DatosCatalogo.curso(curso, anterior));
          periodos.guardar(DatosPeriodo.periodo(periodo));
        });
    Runnable cambiar =
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    curso, nuevo, "OCTAVO", "Octavo", 1, EstadoCurso.ACTIVO));
    comprobarBloqueo(
        tenant,
        "grupo:guardar",
        () -> crearGrupo.crear(new CrearGrupoCommand(periodo, curso, "A", 30)),
        cambiar);
    enTenant(tenant, cambiar);
    enTenant(
        tenant,
        () -> assertThat(cursos.buscar(curso).orElseThrow().nivelEducativoId()).isEqualTo(nuevo));
  }

  @Test
  void grupoConfirmadoImpideDesactivarCursoQueEsperabaElBloqueo() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          periodos.guardar(DatosPeriodo.periodo(periodo));
        });
    Runnable desactivar =
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    curso, nivel, "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO));
    comprobarBloqueo(
        tenant,
        "grupo:guardar",
        () -> crearGrupo.crear(new CrearGrupoCommand(periodo, curso, "A", 30)),
        desactivar);
    enTenant(
        tenant,
        () -> assertThatThrownBy(desactivar::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void rollbackDeServicioLiberaBloqueoYNoPersisteCurso() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    enTenant(tenant, () -> niveles.guardar(DatosCatalogo.nivel(nivel)));
    puerta.activar("curso:guardar");
    puerta.fallar = true;
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<?> futuro =
          ejecutor.submit(
              () ->
                  enTenant(
                      tenant,
                      () -> crearCurso.crear(new CrearCursoCommand(nivel, "NUEVO", "Nuevo", 2))));
      assertThat(puerta.alcanzado.await(10, TimeUnit.SECONDS)).isTrue();
      puerta.liberar.countDown();
      assertThatThrownBy(() -> futuro.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .hasCauseInstanceOf(IllegalStateException.class);
      enTenant(
          tenant,
          () -> {
            assertThat(cursos.listarPorNivel(nivel)).isEmpty();
            desactivar(nivel);
          });
    } finally {
      puerta.liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void comprobarBloqueo(UUID tenant, String punto, Runnable tarea, Runnable competidor)
      throws Exception {
    puerta.activar(punto);
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<?> futuro = ejecutor.submit(() -> enTenant(tenant, tarea));
      assertThat(puerta.alcanzado.await(10, TimeUnit.SECONDS)).isTrue();
      enTenant(
          tenant,
          () ->
              assertThatThrownBy(
                      () ->
                          tx.executeWithoutResult(
                              s -> {
                                jdbc.execute("set local lock_timeout = '500ms'");
                                competidor.run();
                              }))
                  .satisfies(AsercionesConcurrencia::verificarTimeout));
      puerta.liberar.countDown();
      futuro.get(10, TimeUnit.SECONDS);
    } finally {
      puerta.liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void desactivar(UUID nivel) {
    actualizarNivel.actualizar(
        new ActualizarNivelCommand(nivel, "EGB", "Nivel", 1, EstadoNivelEducativo.INACTIVO));
  }

  private static void enTenant(UUID tenant, Runnable tarea) {
    TenantContext.set(tenant);
    try {
      tarea.run();
    } finally {
      TenantContext.clear();
    }
  }

  static class Puerta {
    private volatile String punto = "";
    private volatile boolean fallar;
    private volatile CountDownLatch alcanzado = new CountDownLatch(1);
    private volatile CountDownLatch liberar = new CountDownLatch(1);

    void activar(String siguiente) {
      alcanzado = new CountDownLatch(1);
      liberar = new CountDownLatch(1);
      punto = siguiente;
    }

    void esperar(String actual) throws InterruptedException {
      if (actual.equals(punto)) {
        punto = "";
        alcanzado.countDown();
        if (!liberar.await(10, TimeUnit.SECONDS)) {
          throw new IllegalStateException("Timeout");
        }
        if (fallar) {
          fallar = false;
          throw new IllegalStateException("Rollback de prueba");
        }
      }
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Configuracion {
    @Bean
    Puerta puerta() {
      return new Puerta();
    }

    @Bean
    @Primary
    GradoCursoRepositoryPort cursosInstrumentados(GradoCursoJdbcAdapter original, Puerta puerta) {
      return envolver(original, GradoCursoRepositoryPort.class, "curso", puerta);
    }

    @Bean
    @Primary
    ParaleloGrupoRepositoryPort gruposInstrumentados(
        ParaleloGrupoJdbcAdapter original, Puerta puerta) {
      return envolver(original, ParaleloGrupoRepositoryPort.class, "grupo", puerta);
    }

    private static <T> T envolver(T original, Class<T> tipo, String nombre, Puerta puerta) {
      ProxyFactory factory = new ProxyFactory(original);
      factory.setInterfaces(tipo);
      factory.addAdvice(
          (MethodInterceptor)
              llamada -> {
                String punto = nombre + ":" + llamada.getMethod().getName();
                if (!punto.equals("curso:buscar")) {
                  puerta.esperar(punto);
                }
                Object resultado = llamada.proceed();
                if (punto.equals("curso:buscar")) {
                  puerta.esperar(punto);
                }
                return resultado;
              });
      return tipo.cast(factory.getProxy());
    }
  }
}
