package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class OutboxAcademicoIT {
  @Autowired private CrearPeriodoUseCase crear;
  @Autowired private CrearGrupoUseCase crearGrupo;
  @Autowired private ActualizarCupoUseCase actualizarCupo;
  @Autowired private CerrarGrupoUseCase cerrarGrupo;
  @Autowired private CerrarPeriodoUseCase cerrarPeriodo;
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private PeriodoAcademicoRepositoryPort periodos;
  @Autowired private EventosAcademicosPort eventos;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;

  @Test
  void confirmaNegocioYEventoYAislaInstituciones() {
    UUID tenant = UUID.randomUUID();
    enTenant(
        tenant,
        () -> {
          var periodo = crear.crear(comando());
          var activo = activar.activar(periodo.id(), 0);
          assertThat(activo.version()).isEqualTo(1);
          assertThat(contar()).isEqualTo(1);
          enTenant(UUID.randomUUID(), () -> assertThat(contar()).isZero());
        });
  }

  @Test
  void rollbackYColisionDelOutboxReviertenLaActivacion() {
    enTenant(
        UUID.randomUUID(),
        () -> {
          var periodo = crear.crear(comando());
          assertThatThrownBy(
                  () ->
                      tx.executeWithoutResult(
                          estado -> {
                            activar.activar(periodo.id(), 0);
                            throw new IllegalStateException("rollback");
                          }))
              .isInstanceOf(IllegalStateException.class);
          assertThat(periodos.buscar(periodo.id()).orElseThrow().version()).isZero();
          assertThat(contar()).isZero();
          assertThatThrownBy(
                  () ->
                      tx.executeWithoutResult(
                          estado -> {
                            var activo = activar.activar(periodo.id(), 0);
                            eventos.periodoActivado(activo);
                          }))
              .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
          assertThat(periodos.buscar(periodo.id()).orElseThrow().version()).isZero();
          assertThat(contar()).isZero();
        });
  }

  @Test
  void registraLosCuatroTiposDeEvento() {
    enTenant(
        UUID.randomUUID(),
        () -> {
          UUID nivel = UUID.randomUUID();
          UUID curso = UUID.randomUUID();
          niveles.guardar(DatosCatalogo.nivel(nivel));
          cursos.guardar(DatosCatalogo.curso(curso, nivel));
          var periodo = crear.crear(comando());
          var activo = activar.activar(periodo.id(), 0);
          var grupo = crearGrupo.crear(new CrearGrupoCommand(periodo.id(), curso, "A", 20));
          var actualizado = actualizarCupo.actualizar(new ActualizarCupoCommand(grupo.id(), 25, 0));
          cerrarGrupo.ejecutar(grupo.id(), actualizado.version());
          cerrarPeriodo.ejecutar(periodo.id(), activo.version());
          assertThat(contar()).isEqualTo(4);
        });
  }

  @Test
  void exigeTransaccionExistente() {
    enTenant(
        UUID.randomUUID(),
        () -> {
          var periodo = crear.crear(comando());
          assertThatThrownBy(() -> eventos.periodoActivado(periodo))
              .isInstanceOf(IllegalTransactionStateException.class);
        });
  }

  private long contar() {
    return java.util.Objects.requireNonNull(
        tx.execute(
            status -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)",
                  String.class,
                  TenantContext.require().toString());
              return java.util.Objects.requireNonNull(
                  jdbc.queryForObject("select count(*) from aca_outbox", Long.class));
            }));
  }

  private static CrearPeriodoCommand comando() {
    return new CrearPeriodoCommand(
        "P", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31"));
  }

  private static void enTenant(UUID tenant, Runnable trabajo) {
    var anterior = TenantContext.current();
    TenantContext.set(tenant);
    try {
      trabajo.run();
    } finally {
      if (anterior.isPresent()) {
        TenantContext.set(anterior.orElseThrow());
      } else {
        TenantContext.clear();
      }
    }
  }
}
