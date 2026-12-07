package ec.edu.mentora.peo;

import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.platform.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@PruebaDeIntegracion
@Import(ConsultaPerfilesPrueba.class)
@TestPropertySource(properties = "peo.events.relay-enabled=false")
class RegistroPerfilesIT extends ContextoRegistroPerfilesIT {
  @Test
  void rollbackReviertePerfilYEventoEnLaMismaTransaccion() {
    var tenant = randomUUID();
    TenantContext.set(tenant);
    var persona = personas().crear(new byte[] {1, 2, 3}).id();

    assertThatThrownBy(
            () ->
                transaccion()
                    .executeWithoutResult(
                        estado -> {
                          estudiantes().registrar(persona, "EST-ROLLBACK");
                          throw new IllegalStateException("rollback de prueba");
                        }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("rollback de prueba");

    var perfiles = consultas().contar(tenant, persona);
    assertThat(perfiles).isNotNull().isZero();
    assertThat(outbox().pendientes(100))
        .noneMatch(
            evento ->
                evento.tenantId().equals(tenant)
                    && evento.payload().contains("EVT-PEO-PerfilEstudianteRegistrado"));
  }
}
