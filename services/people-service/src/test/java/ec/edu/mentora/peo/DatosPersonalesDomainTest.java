package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DatosPersonalesDomainTest {
  @Test
  @SuppressWarnings("NullAway")
  void ciphertextRequiresNonemptyBytesAndHasValueEquality() {
    assertThatThrownBy(() -> new DatosPersonalesCifrados(null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DatosPersonalesCifrados(new byte[0]))
        .isInstanceOf(IllegalArgumentException.class);
    byte[] bytes = {2, 4};
    DatosPersonalesCifrados first = new DatosPersonalesCifrados(bytes);
    DatosPersonalesCifrados same = new DatosPersonalesCifrados(new byte[] {2, 4});
    DatosPersonalesCifrados different = new DatosPersonalesCifrados(new byte[] {2, 5});

    assertThat(first).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(different);
    assertThat((Object) first).isNotEqualTo("not encrypted data");
  }

  @Test
  void actualizarPersonaRetainsIdentityAndState() {
    UUID id = UUID.randomUUID();
    Persona actual =
        new Persona(id, new DatosPersonalesCifrados(new byte[] {1}), EstadoPersona.INACTIVA);

    Persona actualizada = actual.actualizarDatos(new DatosPersonalesCifrados(new byte[] {2}));

    assertThat(actualizada.id()).isEqualTo(id);
    assertThat(actualizada.estado()).isEqualTo(EstadoPersona.INACTIVA);
    assertThat(actualizada.datos()).isEqualTo(new DatosPersonalesCifrados(new byte[] {2}));
  }

  @Test
  @SuppressWarnings("NullAway")
  void identityAndStateAreRequired() {
    assertThatThrownBy(
            () ->
                new Persona(
                    null, new DatosPersonalesCifrados(new byte[] {1}), EstadoPersona.ACTIVA))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> new Persona(UUID.randomUUID(), new DatosPersonalesCifrados(new byte[] {1}), null))
        .isInstanceOf(NullPointerException.class);
  }
}
