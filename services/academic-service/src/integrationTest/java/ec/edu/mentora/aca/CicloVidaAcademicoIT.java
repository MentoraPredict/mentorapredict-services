package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.EstadoGrupoIncompatibleException;
import ec.edu.mentora.aca.application.EstadoPeriodoIncompatibleException;
import ec.edu.mentora.aca.application.RecursoAcademicoNoEncontradoException;
import ec.edu.mentora.aca.application.VersionGrupoObsoletaException;
import ec.edu.mentora.aca.application.VersionPeriodoObsoletaException;
import ec.edu.mentora.aca.application.port.in.AbrirGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.in.AnularPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.DatosParaleloGrupo;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.EstadoGrupo;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class CicloVidaAcademicoIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ParaleloGrupoRepositoryPort grupos;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private CerrarPeriodoUseCase cerrarPeriodo;
  @Autowired private AnularPeriodoUseCase anular;
  @Autowired private AbrirGrupoUseCase abrir;
  @Autowired private CerrarGrupoUseCase cerrarGrupo;
  @Autowired private ActualizarCupoUseCase cupo;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;
  @Autowired private ActualizarCursoUseCase actualizarCurso;
  @Autowired private ActualizarNivelUseCase actualizarNivel;

  @Test
  void cerrarGrupoPlanificadoPermiteCerrarPeriodoYConservaHistoria() {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          assertThat(activar.activar(f.periodo(), 0).version()).isEqualTo(1);
          assertThatThrownBy(() -> cerrarPeriodo.ejecutar(f.periodo(), 1))
              .isInstanceOf(ConflictoAcademicoException.class);
          assertThatThrownBy(() -> cerrarGrupo.ejecutar(f.grupo(), 1))
              .isInstanceOf(VersionGrupoObsoletaException.class);
          var grupo = cerrarGrupo.ejecutar(f.grupo(), 0);
          assertThat(grupo.estado()).isEqualTo(EstadoGrupo.CERRADO);
          assertThat(grupo.version()).isEqualTo(1);
          assertThat(grupo.cupo().capacidad()).isEqualTo(30);
          assertThatThrownBy(() -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 1)))
              .isInstanceOf(EstadoGrupoIncompatibleException.class);
          var periodo = cerrarPeriodo.ejecutar(f.periodo(), 1);
          assertThat(periodo.estado()).isEqualTo(EstadoPeriodoAcademico.CERRADO);
          assertThat(periodo.version()).isEqualTo(2);
          assertThat(grupos.buscar(f.grupo())).isPresent();
          assertThatThrownBy(() -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 1)))
              .isInstanceOf(EstadoPeriodoIncompatibleException.class);
        });
  }

  @Test
  void anularExigeSinGruposOperativosYRechazaVersionObsoleta() {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          assertThatThrownBy(() -> anular.ejecutar(f.periodo(), 0))
              .isInstanceOf(ConflictoAcademicoException.class);
          cerrarGrupo.ejecutar(f.grupo(), 0);
          assertThatThrownBy(() -> anular.ejecutar(f.periodo(), 1))
              .isInstanceOf(VersionPeriodoObsoletaException.class);
          assertThat(anular.ejecutar(f.periodo(), 0).estado())
              .isEqualTo(EstadoPeriodoAcademico.ANULADO);
          assertThat(periodos.buscar(f.periodo()).orElseThrow().version()).isEqualTo(1);
          assertThatThrownBy(() -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 1)))
              .isInstanceOf(EstadoPeriodoIncompatibleException.class);
        });
  }

  @Test
  void abrirExigePeriodoActivoYCierreAbiertoQuedaPendiente() {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          assertThatThrownBy(() -> abrir.ejecutar(f.grupo(), 0))
              .isInstanceOf(EstadoPeriodoIncompatibleException.class);
          activar.activar(f.periodo(), 0);
          assertThat(abrir.ejecutar(f.grupo(), 0).estado()).isEqualTo(EstadoGrupo.ABIERTO);
          assertThatThrownBy(() -> cerrarGrupo.ejecutar(f.grupo(), 1))
              .isInstanceOf(EstadoGrupoIncompatibleException.class);
          assertThatThrownBy(() -> cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 0)))
              .isInstanceOf(VersionGrupoObsoletaException.class);
          assertThat(cupo.actualizar(new ActualizarCupoCommand(f.grupo(), 40, 1)).version())
              .isEqualTo(2);
        });
  }

  @Test
  void desactivacionesPreviasSonRechazadasYNoImpidenAbrir() {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          activar.activar(f.periodo(), 0);
          assertThatThrownBy(
                  () ->
                      actualizarNivel.actualizar(
                          new ActualizarNivelCommand(
                              f.nivel(), "EGB", "Nivel", 1, EstadoNivelEducativo.INACTIVO)))
              .isInstanceOf(ConflictoAcademicoException.class);
          assertThatThrownBy(
                  () ->
                      actualizarCurso.actualizar(
                          new ActualizarCursoCommand(
                              f.curso(), f.nivel(), "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO)))
              .isInstanceOf(ConflictoAcademicoException.class);
          assertThat(abrir.ejecutar(f.grupo(), 0).estado()).isEqualTo(EstadoGrupo.ABIERTO);
        });
  }

  @Test
  void grupoOcupadoNoCierraYContextoAjenoNoVeRecursos() {
    Fixture f = new Fixture();
    enTenant(f.tenant(), () -> preparar(f));
    tx.executeWithoutResult(
        s -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, f.tenant().toString());
          jdbc.update(
              "update paralelo_grupo set ocupados=1 where tenant_id=? and id=?",
              f.tenant(),
              f.grupo());
        });
    enTenant(
        f.tenant(),
        () -> {
          assertThatThrownBy(() -> cerrarGrupo.ejecutar(f.grupo(), 0))
              .isInstanceOf(EstadoGrupoIncompatibleException.class);
          assertThat(grupos.buscar(f.grupo()).orElseThrow().cupo().ocupados()).isEqualTo(1);
        });
    enTenant(
        UUID.randomUUID(),
        () ->
            assertThatThrownBy(() -> cerrarGrupo.ejecutar(f.grupo(), 0))
                .isInstanceOf(RecursoAcademicoNoEncontradoException.class));
  }

  @Test
  void rollbackDeCierreConservaEstadoYVersion() {
    Fixture f = new Fixture();
    enTenant(
        f.tenant(),
        () -> {
          preparar(f);
          tx.executeWithoutResult(
              status -> {
                cerrarGrupo.ejecutar(f.grupo(), 0);
                status.setRollbackOnly();
              });
          var grupo = grupos.buscar(f.grupo()).orElseThrow();
          assertThat(grupo.estado()).isEqualTo(EstadoGrupo.PLANIFICADO);
          assertThat(grupo.version()).isZero();
          assertThat(grupo.cupo().capacidad()).isEqualTo(30);
        });
  }

  private void preparar(Fixture f) {
    niveles.guardar(DatosCatalogo.nivel(f.nivel()));
    cursos.guardar(DatosCatalogo.curso(f.curso(), f.nivel()));
    periodos.guardar(DatosPeriodo.periodo(f.periodo()));
    grupos.guardar(
        ParaleloGrupo.planificado(
            f.grupo(), f.periodo(), f.curso(), new DatosParaleloGrupo("A", 30)));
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
