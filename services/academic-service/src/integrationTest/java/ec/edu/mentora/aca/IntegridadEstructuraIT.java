package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.DuplicidadAcademicaException;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Tenant-aware constraints and locked repository reads on PostgreSQL. */
@PruebaDeIntegracion
class IntegridadEstructuraIT {
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;

  @Test
  void lecturasBloqueantesNoVenOtroTenantYExigenContexto() {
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
          periodos.guardar(DatosPeriodo.periodo(periodo));
        });
    enTenant(
        b,
        () ->
            tx.executeWithoutResult(
                s -> {
                  assertThat(niveles.buscarParaValidar(nivel)).isEmpty();
                  assertThat(cursos.buscarParaValidar(curso)).isEmpty();
                  assertThat(periodos.buscarParaValidar(periodo)).isEmpty();
                }));
    TenantContext.clear();
    assertThatThrownBy(() -> tx.executeWithoutResult(s -> niveles.buscarParaValidar(nivel)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> tx.executeWithoutResult(s -> cursos.buscarParaValidar(curso)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> tx.executeWithoutResult(s -> periodos.buscarParaValidar(periodo)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void repositorioTraduceDuplicidadSinRevelarDatosSql() {
    UUID tenant = UUID.randomUUID();
    enTenant(tenant, () -> niveles.guardar(DatosCatalogo.nivel(UUID.randomUUID())));
    enTenant(
        tenant,
        () ->
            assertThatThrownBy(() -> niveles.guardar(DatosCatalogo.nivel(UUID.randomUUID())))
                .isInstanceOf(DuplicidadAcademicaException.class)
                .hasMessage("An academic record already exists"));
  }

  @Test
  void clavesForaneasCompuestasSeCompruebanPorSeparado() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    UUID nivelA = UUID.randomUUID();
    UUID nivelB = UUID.randomUUID();
    UUID cursoA = UUID.randomUUID();
    UUID cursoB = UUID.randomUUID();
    UUID periodoA = UUID.randomUUID();
    UUID periodoB = UUID.randomUUID();
    crearEstructura(a, nivelA, cursoA, periodoA);
    crearEstructura(b, nivelB, cursoB, periodoB);
    falla(
        b,
        "23503",
        () ->
            jdbc.update(
                "insert into grado_curso values (?, ?, ?, 'X', 'X', 2, 'ACTIVO')",
                b,
                UUID.randomUUID(),
                nivelA));
    falla(b, "23503", () -> insertarGrupo(new GrupoSql(b, periodoA, cursoB), "X", 10, 0));
    falla(b, "23503", () -> insertarGrupo(new GrupoSql(b, periodoB, cursoA), "X", 10, 0));
  }

  @Test
  void unicidadYChecksSonBarreraEnPostgres() {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    crearEstructura(tenant, nivel, curso, periodo);
    sql(tenant, () -> insertarGrupo(new GrupoSql(tenant, periodo, curso), "A", 10, 2));
    falla(tenant, "23505", () -> insertarGrupo(new GrupoSql(tenant, periodo, curso), "A", 10, 0));
    falla(tenant, "23514", () -> insertarGrupo(new GrupoSql(tenant, periodo, curso), "B", 0, 0));
    falla(tenant, "23514", () -> insertarGrupo(new GrupoSql(tenant, periodo, curso), "B", 10, 11));
    falla(tenant, "23514", () -> insertarGrupo(new GrupoSql(tenant, periodo, curso), "B", 10, -1));
    falla(
        tenant,
        "23505",
        () ->
            jdbc.update(
                "insert into nivel_educativo values (?, ?, 'EGB', 'Duplicado', 2, 'ACTIVO')",
                tenant,
                UUID.randomUUID()));
    falla(
        tenant,
        "23514",
        () ->
            jdbc.update(
                "insert into periodo_academico values (?, ?, 'INV', 'Invalido', date '2027-01-02',"
                    + " date '2027-01-01', 'PLANIFICADO')",
                tenant,
                UUID.randomUUID()));
  }

  @Test
  void unicidadYEstadosDelCatalogoSeAplicanPorInstitucion() {
    UUID tenant = UUID.randomUUID();
    UUID nivel = UUID.randomUUID();
    UUID curso = UUID.randomUUID();
    UUID periodo = UUID.randomUUID();
    crearEstructura(tenant, nivel, curso, periodo);
    falla(
        tenant,
        "23505",
        () ->
            jdbc.update(
                "insert into nivel_educativo values (?, ?, 'OTRO', 'Nivel', 1, 'ACTIVO')",
                tenant,
                UUID.randomUUID()));
    falla(
        tenant,
        "23505",
        () ->
            jdbc.update(
                "insert into grado_curso values (?, ?, ?, 'OCTAVO', 'Duplicado', 2, 'ACTIVO')",
                tenant,
                UUID.randomUUID(),
                nivel));
    falla(
        tenant,
        "23505",
        () ->
            jdbc.update(
                "insert into grado_curso values (?, ?, ?, 'OTRO', 'Duplicado', 1, 'ACTIVO')",
                tenant,
                UUID.randomUUID(),
                nivel));
    comprobarChecksCatalogo(tenant, nivel);
  }

  private void comprobarChecksCatalogo(UUID tenant, UUID nivel) {
    falla(
        tenant,
        "23514",
        () ->
            jdbc.update(
                "insert into grado_curso values (?, ?, ?, 'OTRO', 'Invalido', 0, 'ACTIVO')",
                tenant,
                UUID.randomUUID(),
                nivel));
    falla(
        tenant,
        "23514",
        () ->
            jdbc.update(
                "insert into nivel_educativo values (?, ?, 'OTRO', 'Nivel', 2, 'DESCONOCIDO')",
                tenant,
                UUID.randomUUID()));
  }

  private void crearEstructura(UUID tenant, UUID nivel, UUID curso, UUID periodo) {
    enTenant(
        tenant,
        () -> {
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          periodos.guardar(DatosPeriodo.periodo(periodo));
        });
  }

  private void insertarGrupo(GrupoSql grupo, String codigo, int capacidad, int ocupados) {
    jdbc.update(
        "insert into paralelo_grupo"
            + " (tenant_id,id,periodo_id,curso_id,codigo,capacidad,ocupados,estado) values"
            + " (?,?,?,?,?,?,?,'PLANIFICADO')",
        grupo.tenant(),
        UUID.randomUUID(),
        grupo.periodo(),
        grupo.curso(),
        codigo,
        capacidad,
        ocupados);
  }

  private record GrupoSql(UUID tenant, UUID periodo, UUID curso) {}

  private void falla(UUID tenant, String estado, Runnable tarea) {
    assertThatThrownBy(() -> sql(tenant, tarea))
        .satisfies(
            error -> {
              Throwable actual = error;
              while (actual != null && !(actual instanceof SQLException)) {
                actual = actual.getCause();
              }
              assertThat(actual).isInstanceOf(SQLException.class);
              assertThat(((SQLException) Objects.requireNonNull(actual)).getSQLState())
                  .isEqualTo(estado);
            });
  }

  private void sql(UUID tenant, Runnable tarea) {
    tx.executeWithoutResult(
        s -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          tarea.run();
        });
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
