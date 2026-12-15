package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.ConflictoAcademicoException;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class DesactivacionAcademicaIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ActualizarNivelUseCase actualizarNivel;
  @Autowired private ActualizarCursoUseCase actualizarCurso;
  @Autowired private TransactionTemplate tx;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void nivelConCursoActivoSeRechazaYConCursoInactivoConservaHistoria() {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          assertThatThrownBy(() -> desactivarNivel(nivel))
              .isInstanceOf(ConflictoAcademicoException.class);
          desactivarCurso(curso, nivel);
          desactivarNivel(nivel);
          assertThat(cursos.buscar(curso).orElseThrow().nivelEducativoId()).isEqualTo(nivel);
          assertThat(cursos.buscar(curso).orElseThrow().estado()).isEqualTo(EstadoCurso.INACTIVO);
        });
  }

  @Test
  void cursoActivoDeOtraInstitucionNoBloqueaNivel() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    enTenant(a, () -> niveles.guardar(DatosCatalogo.nivel(nivel)));
    enTenant(
        b,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(UUID.randomUUID(), nivel));
        });
    enTenant(
        a,
        () -> {
          desactivarNivel(nivel);
          assertThat(niveles.buscar(nivel).orElseThrow().estado())
              .isEqualTo(EstadoNivelEducativo.INACTIVO);
        });
  }

  @Test
  void grupoDeOtroTenantNoBloqueaCursoConMismoId() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    enTenant(
        a,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
        });
    enTenant(
        b,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          periodos.guardar(DatosPeriodo.periodo(periodo));
          insertarGrupo(new Referencias(b, curso, periodo, UUID.randomUUID()), "ACTIVO", "ABIERTO");
        });
    enTenant(
        a,
        () -> {
          desactivarCurso(curso, nivel);
          assertThat(cursos.buscar(curso).orElseThrow().estado()).isEqualTo(EstadoCurso.INACTIVO);
        });
  }

  @Test
  void estadosDePeriodoYGrupoDeterminanSiSePuedeDesactivarCurso() {
    for (String periodoEstado : new String[] {"PLANIFICADO", "ACTIVO", "CERRADO", "ANULADO"}) {
      for (String grupoEstado : new String[] {"PLANIFICADO", "ABIERTO", "CERRADO"}) {
        verificarEstados(periodoEstado, grupoEstado);
      }
    }
  }

  private void verificarEstados(String periodoEstado, String grupoEstado) {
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
          insertarGrupo(new Referencias(tenant, curso, periodo, grupo), periodoEstado, grupoEstado);
          boolean bloquea =
              !periodoEstado.equals("CERRADO")
                  && !periodoEstado.equals("ANULADO")
                  && !grupoEstado.equals("CERRADO");
          if (bloquea) {
            assertThatThrownBy(() -> desactivarCurso(curso, nivel))
                .as("periodo %s, grupo %s", periodoEstado, grupoEstado)
                .isInstanceOf(ConflictoAcademicoException.class);
            assertThat(cursos.buscar(curso).orElseThrow().estado()).isEqualTo(EstadoCurso.ACTIVO);
          } else {
            desactivarCurso(curso, nivel);
            assertThat(cursos.buscar(curso).orElseThrow().estado()).isEqualTo(EstadoCurso.INACTIVO);
          }
          assertThat(contarGrupo(tenant, grupo)).isEqualTo(1);
        });
  }

  private record Referencias(UUID tenant, UUID curso, UUID periodo, UUID grupo) {}

  private void insertarGrupo(Referencias ref, String periodoEstado, String grupoEstado) {
    tx.executeWithoutResult(
        s -> {
          contextoSql(ref.tenant());
          jdbc.update(
              "update periodo_academico set estado=? where tenant_id=? and id=?",
              periodoEstado,
              ref.tenant(),
              ref.periodo());
          jdbc.update(
              "insert into paralelo_grupo"
                  + " (tenant_id,id,periodo_id,curso_id,codigo,capacidad,ocupados,estado) values"
                  + " (?,?,?,?,'A',30,0,?)",
              ref.tenant(),
              ref.grupo(),
              ref.periodo(),
              ref.curso(),
              grupoEstado);
        });
  }

  private int contarGrupo(UUID tenant, UUID grupo) {
    return tx.execute(
        s -> {
          contextoSql(tenant);
          return java.util.Objects.requireNonNull(
              jdbc.queryForObject(
                  "select count(*) from paralelo_grupo where tenant_id=? and id=?",
                  Integer.class,
                  tenant,
                  grupo));
        });
  }

  private void contextoSql(UUID tenant) {
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
  }

  private void desactivarNivel(UUID nivel) {
    actualizarNivel.actualizar(
        new ActualizarNivelCommand(nivel, "EGB", "Nivel", 1, EstadoNivelEducativo.INACTIVO));
  }

  private void desactivarCurso(UUID curso, UUID nivel) {
    actualizarCurso.actualizar(
        new ActualizarCursoCommand(curso, nivel, "OCTAVO", "Octavo", 1, EstadoCurso.INACTIVO));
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
