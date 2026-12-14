package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.EstadoGrupoIncompatibleException;
import ec.edu.mentora.aca.application.VersionGrupoObsoletaException;
import ec.edu.mentora.aca.application.port.in.AbrirGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.AnularPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.DatosParaleloGrupo;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@ContextConfiguration(initializers = PostgresPorRoles.class)
class CicloVidaCarrerasIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ParaleloGrupoRepositoryPort grupos;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private AnularPeriodoUseCase anular;
  @Autowired private CerrarPeriodoUseCase cerrarPeriodo;
  @Autowired private CrearGrupoUseCase crearGrupo;
  @Autowired private CerrarGrupoUseCase cerrarGrupo;
  @Autowired private ActualizarCupoUseCase cupo;
  @Autowired private AbrirGrupoUseCase abrir;
  @Autowired private ActualizarCursoUseCase actualizarCurso;
  @Autowired private TransactionTemplate tx;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void cierreDePeriodoPrimeroImpideCrearGrupo() throws Exception {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          activar.activar(f.periodo(), 0);
        });
    Runnable crear = () -> crearGrupo.crear(new CrearGrupoCommand(f.periodo(), f.curso(), "A", 30));
    competir(f.tenant(), () -> cerrarPeriodo.ejecutar(f.periodo(), 1), crear);
    enTenant(
        f.tenant(),
        () -> assertThatThrownBy(crear::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void grupoPrimeroImpideCerrarPeriodo() throws Exception {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          activar.activar(f.periodo(), 0);
        });
    Runnable crear = () -> crearGrupo.crear(new CrearGrupoCommand(f.periodo(), f.curso(), "A", 30));
    Runnable cerrar = () -> cerrarPeriodo.ejecutar(f.periodo(), 1);
    competir(f.tenant(), crear, cerrar);
    enTenant(
        f.tenant(),
        () -> assertThatThrownBy(cerrar::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void anulacionPrimeroImpideCrearGrupo() throws Exception {
    Fixture f = new Fixture();
    enTenant(f.tenant(), () -> preparar(f));
    Runnable crear = () -> crearGrupo.crear(new CrearGrupoCommand(f.periodo(), f.curso(), "A", 30));
    competir(f.tenant(), () -> anular.ejecutar(f.periodo(), 0), crear);
    enTenant(
        f.tenant(),
        () -> assertThatThrownBy(crear::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void grupoPrimeroImpideAnularPeriodo() throws Exception {
    Fixture f = new Fixture();
    enTenant(f.tenant(), () -> preparar(f));
    Runnable crear = () -> crearGrupo.crear(new CrearGrupoCommand(f.periodo(), f.curso(), "A", 30));
    Runnable cancelar = () -> anular.ejecutar(f.periodo(), 0);
    competir(f.tenant(), crear, cancelar);
    enTenant(
        f.tenant(),
        () -> assertThatThrownBy(cancelar::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  @Test
  void cierreDeGrupoPrimeroImpideCambiarCupo() throws Exception {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          grupos.guardar(
              ParaleloGrupo.planificado(
                  f.grupo(), f.periodo(), f.curso(), new DatosParaleloGrupo("A", 30)));
        });
    Runnable cambiar = () -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 0));
    competir(f.tenant(), () -> cerrarGrupo.ejecutar(f.grupo(), 0), cambiar);
    enTenant(
        f.tenant(),
        () ->
            assertThatThrownBy(() -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 1)))
                .isInstanceOf(EstadoGrupoIncompatibleException.class));
  }

  @Test
  void cambioDeCupoPrimeroInvalidaVersionDeCierre() throws Exception {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          grupos.guardar(
              ParaleloGrupo.planificado(
                  f.grupo(), f.periodo(), f.curso(), new DatosParaleloGrupo("A", 30)));
        });
    Runnable cerrar = () -> cerrarGrupo.ejecutar(f.grupo(), 0);
    competir(
        f.tenant(), () -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 0)), cerrar);
    enTenant(
        f.tenant(),
        () -> {
          assertThatThrownBy(cerrar::run).isInstanceOf(VersionGrupoObsoletaException.class);
          assertThat(cerrarGrupo.ejecutar(f.grupo(), 1).cupo().capacidad()).isEqualTo(40);
        });
  }

  @Test
  void aperturaPrimeroBloqueaDesactivacionDeCurso() throws Exception {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          activar.activar(f.periodo(), 0);
          grupos.guardar(
              ParaleloGrupo.planificado(
                  f.grupo(), f.periodo(), f.curso(), new DatosParaleloGrupo("A", 30)));
        });
    Runnable desactivar =
        () ->
            actualizarCurso.actualizar(
                new ActualizarCursoCommand(
                    f.curso(), f.nivel(), "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO));
    competir(f.tenant(), () -> abrir.ejecutar(f.grupo(), 0), desactivar);
    enTenant(
        f.tenant(),
        () -> assertThatThrownBy(desactivar::run).isInstanceOf(ConflictoAcademicoException.class));
  }

  private void preparar(Fixture f) {
    niveles.guardar(DatosCatalogo.nivel(f.nivel()));
    cursos.guardar(DatosCatalogo.curso(f.curso(), f.nivel()));
    periodos.guardar(DatosPeriodo.periodo(f.periodo()));
  }

  private void competir(UUID tenant, Runnable primero, Runnable segundo) throws Exception {
    CountDownLatch listo = new CountDownLatch(1);
    CountDownLatch liberar = new CountDownLatch(1);
    ExecutorService ejecutor = Executors.newSingleThreadExecutor();
    try {
      Future<?> titular =
          ejecutor.submit(
              () ->
                  enTenant(
                      tenant,
                      () ->
                          tx.executeWithoutResult(
                              s -> {
                                primero.run();
                                listo.countDown();
                                esperar(liberar);
                              })));
      assertThat(listo.await(10, TimeUnit.SECONDS)).isTrue();
      enTenant(
          tenant,
          () ->
              assertThatThrownBy(
                      () ->
                          tx.executeWithoutResult(
                              s -> {
                                jdbc.execute("set local lock_timeout='500ms'");
                                segundo.run();
                              }))
                  .satisfies(AsercionesConcurrencia::verificarTimeout));
      liberar.countDown();
      titular.get(10, TimeUnit.SECONDS);
    } finally {
      liberar.countDown();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private static void esperar(CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("Timeout");
      }
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(ex);
    }
  }

  private record Fixture(UUID tenant, UUID nivel, UUID curso, UUID periodo, UUID grupo) {
    Fixture() {
      this(
          UUID.randomUUID(),
          UUID.randomUUID(),
          UUID.randomUUID(),
          UUID.randomUUID(),
          UUID.randomUUID());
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
}
