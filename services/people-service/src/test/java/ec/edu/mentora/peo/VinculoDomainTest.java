package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VinculoDomainTest {
  @Test
  @SuppressWarnings("NullAway")
  void eachEndpointAndRelationshipTypeIsRequired() {
    UUID estudiante = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    assertThatThrownBy(
            () ->
                new VinculoEstudianteRepresentante(
                    null, representante, VinculoEstudianteRepresentante.TipoVinculo.OTRO, false))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () ->
                new VinculoEstudianteRepresentante(
                    estudiante, null, VinculoEstudianteRepresentante.TipoVinculo.OTRO, false))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> new VinculoEstudianteRepresentante(estudiante, representante, null, false))
        .isInstanceOf(NullPointerException.class);
  }
}
