package ec.edu.mentora.peo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.port.out.CifradoDatosPersonalesPort;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PersonasCifradoBackendServiceTest {
  private final RegistrarPersonaService registrar = mock(RegistrarPersonaService.class);
  private final ActualizarPersonaService actualizar = mock(ActualizarPersonaService.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final UUID tenant = UUID.randomUUID();
  private final UUID persona = UUID.randomUUID();
  private final byte[] sobre = {4, 5, 6};
  private final CifradoDatosPersonalesPort cifrado =
      (datos, institucion, registro) -> {
        assertThat(institucion).isEqualTo(tenant);
        assertThat(registro).isEqualTo(persona);
        assertThat(datos).isNotEmpty();
        return sobre;
      };
  private final PersonasCifradoBackendService servicio =
      new PersonasCifradoBackendService(registrar, actualizar, cifrado, ids);

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void asignaIdAntesDeCifrarYReutilizaRegistroYActualizacion() {
    TenantContext.set(tenant);
    when(ids.newId()).thenReturn(persona);
    servicio.crear("ficticio");
    verify(registrar).crearConId(persona, sobre);
    servicio.actualizar(persona, "actualizado");
    verify(actualizar).actualizar(persona, sobre);
  }

  @Test
  void rechazaSinTenantAntesDePersistir() {
    TenantContext.clear();
    assertThatThrownBy(() -> servicio.crear("ficticio")).isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(ids, registrar, actualizar);
  }
}
