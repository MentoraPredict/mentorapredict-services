package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearCursoCommand;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.interceptor.TransactionAttributeSource;
import org.springframework.transaction.support.TransactionTemplate;

/** Exercises Spring proxies and transaction-scoped locks with real PostgreSQL. */
@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@ContextConfiguration(initializers = PostgresPorRoles.class)
class CarrerasEstadoIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private CrearCursoUseCase crearCurso;
  @Autowired private ActualizarCursoUseCase actualizarCurso;
  @Autowired private ActualizarNivelUseCase actualizarNivel;
  @Autowired private CrearGrupoUseCase crearGrupo;
  @Autowired private ActivarPeriodoUseCase activarPeriodo;
  @Autowired private ActualizarPeriodoUseCase actualizarPeriodo;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionAttributeSource atributos;

  @Test
  void cursosYGruposSonServiciosTransaccionalesDeSpring() throws Exception {
    assertThat(AopUtils.isAopProxy(crearCurso)).isTrue();
    assertThat(AopUtils.isAopProxy(actualizarCurso)).isTrue();
    assertThat(AopUtils.isAopProxy(crearGrupo)).isTrue();
    assertThat(
            atributos.getTransactionAttribute(
                CrearCursoUseCase.class.getMethod("crear", CrearCursoCommand.class),
                AopUtils.getTargetClass(crearCurso)))
        .isNotNull();
    assertThat(
            atributos.getTransactionAttribute(
                ActualizarCursoUseCase.class.getMethod("actualizar", ActualizarCursoCommand.class),
                AopUtils.getTargetClass(actualizarCurso)))
        .isNotNull();
  }

  @Test
  void crearYActualizarCursoMantienenBloqueoHastaCommitORollback() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
        });
    mantener(
        tenant,
        false,
        () -> crearCurso.crear(new CrearCursoCommand(nivel, "NUEVO", "Nuevo", 2)),
        () -> desactivar(nivel));
    mantener(
        tenant,
        true,
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    curso, nivel, "OCTAVO", "Editado", 1, EstadoCurso.ACTIVO)),
        () -> desactivar(nivel));
    enTenant(
        tenant,
        () -> {
          assertThat(cursos.buscar(curso).orElseThrow().nombre()).isEqualTo("Octavo");
          assertThatThrownBy(() -> desactivar(nivel))
              .isInstanceOf(ConflictoAcademicoException.class);
        });
  }

  @Test
  void cambioDeNivelPrimeroBloqueaLaValidacionYSeRechazaTrasCommit() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    enTenant(tenant, () -> niveles.guardar(DatosCatalogo.nivel(nivel)));
    Runnable crear = () -> crearCurso.crear(new CrearCursoCommand(nivel, "NUEVO", "Nuevo", 2));
    mantener(tenant, false, () -> desactivar(nivel), crear);
    enTenant(
        tenant,
        () -> assertThatThrownBy(crear::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void grupoRetieneBloqueosDePeriodoNivelYCurso() throws Exception {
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
    Runnable crear = () -> crearGrupo.crear(new CrearGrupoCommand(periodo, curso, "A", 30));
    mantenerGrupo(tenant, crear, new GrupoIds(nivel, curso, periodo));
    enTenant(
        tenant,
        () -> {
          actualizarCurso.actualizar(
              new ActualizarCursoCommand(
                  curso, nivel, "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO));
          desactivar(nivel);
          assertThatThrownBy(crear::run).isInstanceOf(ConflictoAcademicoException.class);
        });
  }

  @Test
  void cursoDesactivadoPrimeroImpideCrearGrupo() throws Exception {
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
    Runnable desactivarCurso =
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    curso, nivel, "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO));
    Runnable crear = () -> crearGrupo.crear(new CrearGrupoCommand(periodo, curso, "A", 30));
    mantener(tenant, false, desactivarCurso, crear);
    enTenant(
        tenant,
        () -> assertThatThrownBy(crear::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  private void mantenerGrupo(UUID tenant, Runnable crear, GrupoIds ids) throws Exception {
    mantener(tenant, true, crear, () -> desactivar(ids.nivel()));
    mantener(
        tenant,
        true,
        crear,
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    ids.curso(), ids.nivel(), "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO)));
    mantener(
        tenant,
        true,
        crear,
        () ->
            jdbc.update(
                "update periodo_academico set estado = 'CERRADO' where tenant_id = ? and id = ?",
                tenant,
                ids.periodo()));
  }

  private record GrupoIds(UUID nivel, UUID curso, UUID periodo) {}

  @Test
  void activacionYEdicionRespetanElOrdenSinPerderCampos() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(tenant, () -> periodos.guardar(DatosPeriodo.periodo(periodo)));
    Runnable editar =
        () ->
            actualizarPeriodo.actualizar(
                new ActualizarPeriodoCommand(
                    periodo,
                    "2026-A",
                    "Editado",
                    LocalDate.parse("2026-09-01"),
                    LocalDate.parse("2027-06-30"),
                    0));
    mantener(tenant, false, editar, () -> activarPeriodo.activar(periodo, 0));
    enTenant(
        tenant, () -> assertThat(activarPeriodo.activar(periodo, 1).nombre()).isEqualTo("Editado"));
    enTenant(
        tenant,
        () -> assertThatThrownBy(editar::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void activacionPrimeroImpideEdicionYElBloqueoEsPorTenant() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID otro = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(tenant, () -> periodos.guardar(DatosPeriodo.periodo(periodo)));
    enTenant(otro, () -> periodos.guardar(DatosPeriodo.periodo(periodo)));
    Runnable editar =
        () ->
            actualizarPeriodo.actualizar(
                new ActualizarPeriodoCommand(
                    periodo,
                    "2026-A",
                    "Editado",
                    LocalDate.parse("2026-09-01"),
                    LocalDate.parse("2027-06-30"),
                    0));
    mantener(tenant, false, () -> activarPeriodo.activar(periodo, 0), editar);
    enTenant(otro, editar);
    enTenant(
        tenant,
        () ->
            assertThat(periodos.buscar(periodo).orElseThrow().nombre())
                .isEqualTo("Periodo 2026-A"));
  }

  @Test
  void dosActivacionesMismoTenantCompitenPorIndiceUnico() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID primero = UUID.randomUUID();
    UUID segundo = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          periodos.guardar(DatosPeriodo.periodo(primero));
          var original = DatosPeriodo.periodo(segundo);
          periodos.guardar(
              new ec.edu.mentora.aca.domain.PeriodoAcademico(
                  segundo,
                  new ec.edu.mentora.aca.domain.CodigoInstitucional("2026-B"),
                  original.nombre(),
                  original.fechaInicio(),
                  original.fechaFin(),
                  original.estado(),
                  0));
        });
    mantener(
        tenant,
        false,
        () -> activarPeriodo.activar(primero, 0),
        () -> activarPeriodo.activar(segundo, 0));
    enTenant(
        tenant,
        () ->
            assertThatThrownBy(() -> activarPeriodo.activar(segundo, 0))
                .isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void bloqueoDeNivelNoImpideModificarElMismoIdEnOtroTenant() throws Exception {
    UUID primero = UUID.randomUUID();
    UUID segundo = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    enTenant(primero, () -> niveles.guardar(DatosCatalogo.nivel(nivel)));
    enTenant(segundo, () -> niveles.guardar(DatosCatalogo.nivel(nivel)));
    CountDownLatch adquirido = new CountDownLatch(1);
    CountDownLatch liberar = new CountDownLatch(1);
    ExecutorService ejecutor = Executors.newFixedThreadPool(2);
    try {
      Future<?> titular =
          ejecutor.submit(
              () ->
                  enTenant(
                      primero,
                      () ->
                          transaccion.executeWithoutResult(
                              status -> {
                                crearCurso.crear(new CrearCursoCommand(nivel, "NUEVO", "Nuevo", 2));
                                adquirido.countDown();
                                esperar(liberar);
                              })));
      assertThat(adquirido.await(10, TimeUnit.SECONDS)).isTrue();
      Future<?> otro = ejecutor.submit(() -> enTenant(segundo, () -> desactivar(nivel)));
      otro.get(10, TimeUnit.SECONDS);
      liberar.countDown();
      titular.get(10, TimeUnit.SECONDS);
    } finally {
      liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void desactivar(UUID nivel) {
    actualizarNivel.actualizar(
        new ActualizarNivelCommand(nivel, "EGB", "Nivel", 1, EstadoNivelEducativo.INACTIVO));
  }

  private void mantener(UUID tenant, boolean rollback, Runnable titular, Runnable competidor)
      throws Exception {
    CountDownLatch adquirido = new CountDownLatch(1);
    CountDownLatch liberar = new CountDownLatch(1);
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<?> futuro =
          ejecutor.submit(
              () ->
                  enTenant(
                      tenant,
                      () ->
                          transaccion.executeWithoutResult(
                              status -> {
                                titular.run();
                                adquirido.countDown();
                                esperar(liberar);
                                if (rollback) {
                                  status.setRollbackOnly();
                                }
                              })));
      assertThat(adquirido.await(10, TimeUnit.SECONDS)).as("operacion inicial").isTrue();
      verificarBloqueo(tenant, competidor);
      liberar.countDown();
      futuro.get(10, TimeUnit.SECONDS);
    } finally {
      liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void verificarBloqueo(UUID tenant, Runnable competidor) {
    enTenant(
        tenant,
        () ->
            assertThatThrownBy(
                    () ->
                        transaccion.executeWithoutResult(
                            status -> {
                              jdbc.execute("set local lock_timeout = '500ms'");
                              jdbc.queryForObject(
                                  "select set_config('app.tenant_id', ?, true)",
                                  String.class,
                                  tenant.toString());
                              competidor.run();
                            }))
                .satisfies(CarrerasEstadoIT::esTimeoutDeBloqueo));
  }

  private static void esTimeoutDeBloqueo(Throwable error) {
    Throwable actual = error;
    while (actual != null && !(actual instanceof SQLException)) {
      actual = actual.getCause();
    }
    assertThat(actual).isInstanceOf(SQLException.class);
    SQLException sqlException = (SQLException) Objects.requireNonNull(actual);
    assertThat(sqlException.getSQLState()).isEqualTo("55P03");
  }

  private static void esperar(CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("Timed out waiting for transaction release");
      }
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(ex);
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
}
