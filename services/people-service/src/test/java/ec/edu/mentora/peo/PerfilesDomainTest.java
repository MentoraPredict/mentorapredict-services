package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PerfilesDomainTest {
  @Test
  @SuppressWarnings("NullAway")
  void profilesNormalizeCodesAndRequireValidValues() {
    UUID id = UUID.randomUUID();
    assertThat(new PerfilDocente(id, " DOC-1 ", EstadoPerfil.ACTIVO).codigoInstitucional())
        .isEqualTo("DOC-1");
    assertThat(new PerfilEstudiante(id, " EST-1 ", EstadoPerfil.INACTIVO).codigoInstitucional())
        .isEqualTo("EST-1");
    assertThat(new PerfilRepresentante(id, EstadoPerfil.ACTIVO).estado())
        .isEqualTo(EstadoPerfil.ACTIVO);

    assertThatThrownBy(() -> new PerfilDocente(id, " ", EstadoPerfil.ACTIVO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PerfilEstudiante(id, null, EstadoPerfil.ACTIVO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PerfilRepresentante(id, null))
        .isInstanceOf(NullPointerException.class);
  }
}
