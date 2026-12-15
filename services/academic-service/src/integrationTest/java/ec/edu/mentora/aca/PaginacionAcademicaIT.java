package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.RecursoAcademicoNoEncontradoException;
import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.DatosParaleloGrupo;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class PaginacionAcademicaIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private ParaleloGrupoRepositoryPort grupos;
  @Autowired private ConsultarNivelesUseCase consultarNiveles;
  @Autowired private ConsultarPeriodosUseCase consultarPeriodos;
  @Autowired private ConsultarCursosUseCase consultarCursos;
  @Autowired private ConsultarGruposUseCase consultarGrupos;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;

  @Test
  void paginasEstablesYResultadosVacios() {
    UUID tenant = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          assertThat(consultarNiveles.pagina(pagina(2)).elementos()).isEmpty();
          for (int i = 1; i <= 5; i++) {
            niveles.guardar(
                new NivelEducativo(
                    new UUID(0, i),
                    new CodigoInstitucional("N" + i),
                    "Nivel",
                    i,
                    EstadoNivelEducativo.ACTIVO));
          }
          var primera = consultarNiveles.pagina(pagina(2));
          var segunda = consultarNiveles.pagina(new SolicitudPagina(2, primera.siguiente()));
          var ultima = consultarNiveles.pagina(new SolicitudPagina(2, segunda.siguiente()));
          assertThat(primera.elementos())
              .extracting(NivelEducativo::id)
              .containsExactly(new UUID(0, 1), new UUID(0, 2));
          assertThat(segunda.elementos())
              .extracting(NivelEducativo::id)
              .containsExactly(new UUID(0, 3), new UUID(0, 4));
          assertThat(ultima.elementos())
              .extracting(NivelEducativo::id)
              .containsExactly(new UUID(0, 5));
          assertThat(ultima.siguiente()).isEmpty();
          assertThat(consultarNiveles.pagina(pagina(0)).elementos()).hasSize(5);
          assertThat(consultarNiveles.pagina(pagina(200)).elementos()).hasSize(5);
        });
    comprobarMismoIdEnOtroTenant();
  }

  private void comprobarMismoIdEnOtroTenant() {
    UUID otro = UUID.randomUUID();
    enTenant(
        otro,
        () -> {
          niveles.guardar(
              new NivelEducativo(
                  new UUID(0, 1),
                  new CodigoInstitucional("OTRO"),
                  "Otro tenant",
                  1,
                  EstadoNivelEducativo.ACTIVO));
          var pagina = consultarNiveles.pagina(pagina(2));
          assertThat(pagina.elementos()).hasSize(1);
          assertThat(pagina.elementos().get(0).nombre()).isEqualTo("Otro tenant");
        });
  }

  @Test
  void filtrosYReferenciasAjenas() {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    UUID otroNivel = UUID.randomUUID();
    UUID otroCurso = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          niveles.guardar(NivelEducativo.activo(otroNivel, "OTRO", "Otro", 2));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          cursos.guardar(DatosCatalogo.curso(otroCurso, otroNivel));
          periodos.guardar(DatosPeriodo.periodo(periodo));
          grupos.guardar(
              ParaleloGrupo.planificado(
                  UUID.randomUUID(), periodo, curso, new DatosParaleloGrupo("A", 20)));
          assertThat(consultarCursos.paginaPorNivel(nivel, pagina(1)).elementos()).hasSize(1);
          assertThat(consultarGrupos.paginaPorPeriodo(periodo, pagina(1)).elementos()).hasSize(1);
        });
    enTenant(
        UUID.randomUUID(),
        () -> {
          assertThatThrownBy(() -> consultarCursos.paginaPorNivel(nivel, pagina(2)))
              .isInstanceOf(RecursoAcademicoNoEncontradoException.class);
          assertThatThrownBy(() -> consultarGrupos.paginaPorPeriodo(periodo, pagina(2)))
              .isInstanceOf(RecursoAcademicoNoEncontradoException.class);
        });
  }

  @Test
  void periodosSeOrdenanPorIdYPaginanSinDuplicados() {
    UUID tenant = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          var base = DatosPeriodo.periodo(new UUID(0, 3));
          periodos.guardar(base);
          periodos.guardar(
              new PeriodoAcademico(
                  new UUID(0, 1),
                  new CodigoInstitucional("OTRO"),
                  base.nombre(),
                  base.fechaInicio(),
                  base.fechaFin(),
                  base.estado(),
                  0));
          var primera = consultarPeriodos.pagina(pagina(1));
          var segunda = consultarPeriodos.pagina(new SolicitudPagina(1, primera.siguiente()));
          assertThat(primera.elementos())
              .extracting(PeriodoAcademico::id)
              .containsExactly(new UUID(0, 1));
          assertThat(segunda.elementos())
              .extracting(PeriodoAcademico::id)
              .containsExactly(new UUID(0, 3));
          assertThat(segunda.siguiente()).isEmpty();
        });
  }

  @Test
  void tamanosPredeterminadoYMaximoAcotanColeccionesGrandes() {
    UUID tenant = UUID.randomUUID();
    tx.executeWithoutResult(
        s -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          jdbc.update(
              "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) select ?,"
                  + " md5(n::text)::uuid, 'N' || n, 'Nivel', n, 'ACTIVO' from generate_series(1,"
                  + " 201) n",
              tenant);
        });
    enTenant(
        tenant,
        () -> {
          assertThat(consultarNiveles.pagina(pagina(0)).elementos()).hasSize(50);
          var primera = consultarNiveles.pagina(pagina(200));
          var ultima = consultarNiveles.pagina(new SolicitudPagina(200, primera.siguiente()));
          assertThat(primera.elementos()).hasSize(200);
          assertThat(ultima.elementos()).hasSize(1);
          assertThat(ultima.siguiente()).isEmpty();
          assertThat(primera.elementos()).doesNotContain(ultima.elementos().get(0));
        });
  }

  @Test
  void cambiosEntrePaginasNoPrometenInstantanea() throws Exception {
    UUID tenant = UUID.randomUUID();
    TenantContext.set(tenant);
    var ejecutor = Executors.newSingleThreadExecutor();
    try {
      guardarNivel(1);
      guardarNivel(3);
      guardarNivel(5);
      var primera = consultarNiveles.pagina(pagina(1));
      ejecutor
          .submit(() -> enTenant(tenant, () -> cambiarEntrePaginas(tenant)))
          .get(10, TimeUnit.SECONDS);
      var siguiente = consultarNiveles.pagina(new SolicitudPagina(2, primera.siguiente()));
      assertThat(siguiente.elementos())
          .extracting(NivelEducativo::id)
          .containsExactly(new UUID(0, 2), new UUID(0, 5));
    } finally {
      TenantContext.clear();
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void cambiarEntrePaginas(UUID tenant) {
    guardarNivel(2);
    tx.executeWithoutResult(
        s -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          jdbc.update(
              "delete from nivel_educativo where tenant_id=? and id=?", tenant, new UUID(0, 3));
        });
  }

  private void guardarNivel(int numero) {
    niveles.guardar(
        new NivelEducativo(
            new UUID(0, numero),
            new CodigoInstitucional("N" + numero),
            "Nivel",
            numero,
            EstadoNivelEducativo.ACTIVO));
  }

  private static SolicitudPagina pagina(int tamano) {
    return new SolicitudPagina(tamano, Optional.empty());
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
