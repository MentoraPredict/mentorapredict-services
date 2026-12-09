package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaQueriesJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PruebaDeIntegracion
class AislamientoRlsIT {
  @Autowired private PersonaCommandsJdbcAdapter comandos;
  @Autowired private PersonaQueriesJdbcAdapter consultas;
  private final UUID persona = UUID.randomUUID();
  private final UUID tenantA = UUID.randomUUID();
  private final UUID tenantB = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void datosSoloSonVisiblesParaElTenantActual() {
    TenantContext.set(tenantA);
    comandos.crear(
        new Persona(
            persona, new DatosPersonalesCifrados(new byte[] {1, 2, 3}), EstadoPersona.ACTIVA));
    assertThat(consultas.buscar(persona)).isPresent();

    TenantContext.set(tenantB);
    assertThat(consultas.buscar(persona)).isEmpty();
  }

  @Test
  void repositorioFallaSinTenantAutenticado() {
    assertThatThrownBy(() -> consultas.buscar(persona)).isInstanceOf(IllegalStateException.class);
  }
}
