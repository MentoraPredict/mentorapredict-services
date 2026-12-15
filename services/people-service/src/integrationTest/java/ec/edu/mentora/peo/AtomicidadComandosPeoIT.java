package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.port.in.ActualizarPersonaUseCase;
import ec.edu.mentora.peo.application.port.in.AsociarRepresentanteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilDocenteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilRepresentanteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante.TipoVinculo;
import ec.edu.mentora.peo.infrastructure.PerfilesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class AtomicidadComandosPeoIT {
  @Autowired private RegistrarPersonaUseCase registrar;
  @Autowired private ActualizarPersonaUseCase actualizar;
  @Autowired private RegistrarPerfilEstudianteUseCase estudiantes;
  @Autowired private RegistrarPerfilDocenteUseCase docentes;
  @Autowired private RegistrarPerfilRepresentanteUseCase representantes;
  @Autowired private AsociarRepresentanteUseCase vinculos;
  @Autowired private PersonaCommandsJdbcAdapter personas;
  @Autowired private PerfilesJdbcAdapter perfiles;
  @Autowired private OutboxEventoPeoAdapter outbox;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private JdbcTemplate jdbc;
  @MockitoBean private IdGenerator ids;

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void cadaComandoConfirmaNegocioYEvento() {
    for (Comando comando : Comando.values()) {
      var caso = preparar(comando);
      ejecutar(caso);
      assertThat(cambioPersistido(caso)).as(comando.name()).isTrue();
      assertThat(eventos(caso)).as(comando.name()).isEqualTo(1);
    }
  }

  @Test
  void cadaComandoRevierteNegocioYEventoSiFallaLaTransaccion() {
    for (Comando comando : Comando.values()) {
      var caso = preparar(comando);
      assertThatThrownBy(
              () ->
                  transaccion.executeWithoutResult(
                      estado -> {
                        ejecutar(caso);
                        throw new IllegalStateException("rollback de prueba");
                      }))
          .as(comando.name())
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("rollback de prueba");
      assertThat(cambioPersistido(caso)).as(comando.name()).isFalse();
      assertThat(eventos(caso)).as(comando.name()).isZero();
    }
  }

  @Test
  void cadaComandoRevierteNegocioSiFallaLaInsercionDelEvento() {
    for (Comando comando : Comando.values()) {
      var caso = preparar(comando);
      UUID duplicado = UUID.randomUUID();
      transaccion.executeWithoutResult(
          estado -> outbox.registrar(EventoOutboxPrueba.crear(duplicado, caso.tenant())));
      if (comando == Comando.PERSONA) {
        when(ids.newId()).thenReturn(caso.persona(), duplicado);
      } else {
        when(ids.newId()).thenReturn(duplicado);
      }
      assertThatThrownBy(() -> ejecutar(caso))
          .as(comando.name())
          .isInstanceOf(DataIntegrityViolationException.class);
      assertThat(cambioPersistido(caso)).as(comando.name()).isFalse();
      assertThat(eventos(caso)).as(comando.name()).isZero();
      assertThat(Arrays.stream(outbox.pendientes(1000)).filter(e -> e.id().equals(duplicado)))
          .hasSize(1);
    }
  }

  private Caso preparar(Comando comando) {
    UUID tenant = UUID.randomUUID();
    UUID persona = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    TenantContext.set(tenant);
    when(ids.newId()).thenAnswer(invocacion -> UUID.randomUUID());
    if (comando != Comando.PERSONA) {
      personas.crear(Persona.registrar(persona, new byte[] {1}));
    } else {
      when(ids.newId()).thenReturn(persona, UUID.randomUUID());
    }
    if (comando == Comando.VINCULO) {
      personas.crear(Persona.registrar(representante, new byte[] {1}));
      perfiles.guardar(PerfilEstudiante.registrar(persona, "estudiante"));
      perfiles.guardar(PerfilRepresentante.registrar(representante));
    }
    return new Caso(comando, tenant, persona, representante);
  }

  private void ejecutar(Caso caso) {
    switch (caso.comando()) {
      case PERSONA -> registrar.crear(new byte[] {1});
      case DATOS -> actualizar.actualizar(caso.persona(), new byte[] {2});
      case ESTUDIANTE -> estudiantes.registrar(caso.persona(), "estudiante");
      case DOCENTE -> docentes.registrar(caso.persona(), "docente");
      case REPRESENTANTE -> representantes.registrar(caso.persona());
      case VINCULO ->
          vinculos.asociar(caso.persona(), caso.representante(), TipoVinculo.MADRE, true);
    }
  }

  private boolean cambioPersistido(Caso caso) {
    return Boolean.TRUE.equals(
        transaccion.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)",
                  String.class,
                  caso.tenant().toString());
              String sql =
                  switch (caso.comando()) {
                    case PERSONA -> "select exists(select 1 from persona where id = ?)";
                    case DATOS ->
                        "select exists(select 1 from persona where id = ? and datos_cifrados = decode('02', 'hex'))";
                    case ESTUDIANTE ->
                        "select exists(select 1 from perfil_estudiante where persona_id = ?)";
                    case DOCENTE ->
                        "select exists(select 1 from perfil_docente where persona_id = ?)";
                    case REPRESENTANTE ->
                        "select exists(select 1 from perfil_representante where persona_id = ?)";
                    case VINCULO ->
                        "select exists(select 1 from vinculo_estudiante_representante where estudiante_id = ?)";
                  };
              return Objects.requireNonNull(
                  jdbc.queryForObject(sql, Boolean.class, caso.persona()));
            }));
  }

  private long eventos(Caso caso) {
    return Arrays.stream(outbox.pendientes(1000))
        .filter(e -> e.tenantId().equals(caso.tenant()))
        .filter(e -> !e.payload().contains("\"synthetic\""))
        .filter(e -> e.payload().contains(caso.comando().evento))
        .count();
  }

  private enum Comando {
    PERSONA("EVT-PEO-PersonaRegistrada"),
    DATOS("EVT-PEO-DatosPersonalesActualizados"),
    ESTUDIANTE("EVT-PEO-PerfilEstudianteRegistrado"),
    DOCENTE("EVT-PEO-PerfilDocenteRegistrado"),
    REPRESENTANTE("EVT-PEO-PerfilRepresentanteRegistrado"),
    VINCULO("EVT-PEO-VinculoFamiliarRegistrado");

    private final String evento;

    Comando(String evento) {
      this.evento = evento;
    }
  }

  private record Caso(Comando comando, UUID tenant, UUID persona, UUID representante) {}
}
