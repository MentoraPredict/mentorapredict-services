package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ModeloPersonasTest {
  @Test
  @SuppressWarnings("NullAway")
  void personaRequiereDatosCifrados() {
    UUID id = UUID.randomUUID();
    assertThatThrownBy(() -> new Persona(id, null, EstadoPersona.ACTIVA))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void datosCifradosNoExponenElArregloInterno() {
    byte[] original = {1, 2, 3};
    DatosPersonalesCifrados datos = new DatosPersonalesCifrados(original);
    original[0] = 9;
    byte[] recuperado = datos.valor();
    recuperado[1] = 9;
    assertThat(datos.valor()).containsExactly(1, 2, 3);
  }

  @Test
  void perfilEstudianteRequiereCodigoInstitucional() {
    assertThatThrownBy(() -> new PerfilEstudiante(UUID.randomUUID(), "  ", EstadoPerfil.ACTIVO))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void vinculoNoPermiteAutorepresentacion() {
    UUID id = UUID.randomUUID();
    assertThatThrownBy(
            () ->
                new VinculoEstudianteRepresentante(
                    id, id, VinculoEstudianteRepresentante.TipoVinculo.OTRO, false))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void vinculoValidoConservaTipoYPrincipalidad() {
    VinculoEstudianteRepresentante vinculo =
        new VinculoEstudianteRepresentante(
            UUID.randomUUID(),
            UUID.randomUUID(),
            VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL,
            true);
    assertThat(vinculo.tipo()).isEqualTo(VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL);
    assertThat(vinculo.principal()).isTrue();
  }
}
