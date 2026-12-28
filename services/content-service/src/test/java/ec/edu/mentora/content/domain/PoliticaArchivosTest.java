package ec.edu.mentora.content.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Allowed MIME types and size limits of signed upload links. */
@SuppressWarnings("NullAway")
class PoliticaArchivosTest {

  @Test
  void allowedTypesAreNormalizedWithoutParameters() {
    assertThat(PoliticaArchivos.validarTipoMime(" APPLICATION/PDF ; charset=binary "))
        .isEqualTo("application/pdf");
    assertThat(PoliticaArchivos.validarTipoMime("image/png")).isEqualTo("image/png");
    assertThat(PoliticaArchivos.validarTipoMime("image/jpeg")).isEqualTo("image/jpeg");
    assertThat(PoliticaArchivos.validarTipoMime("image/webp")).isEqualTo("image/webp");
    assertThat(PoliticaArchivos.validarTipoMime("image/gif")).isEqualTo("image/gif");
    assertThat(PoliticaArchivos.validarTipoMime("text/plain")).isEqualTo("text/plain");
    assertThat(PoliticaArchivos.validarTipoMime("text/csv")).isEqualTo("text/csv");
    assertThat(PoliticaArchivos.validarTipoMime("application/msword"))
        .isEqualTo("application/msword");
    assertThat(PoliticaArchivos.validarTipoMime("application/vnd.ms-excel"))
        .isEqualTo("application/vnd.ms-excel");
    assertThat(PoliticaArchivos.validarTipoMime("application/vnd.ms-powerpoint"))
        .isEqualTo("application/vnd.ms-powerpoint");
    assertThat(
            PoliticaArchivos.validarTipoMime(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    assertThat(
            PoliticaArchivos.validarTipoMime(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    assertThat(
            PoliticaArchivos.validarTipoMime(
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"))
        .isEqualTo("application/vnd.openxmlformats-officedocument.presentationml.presentation");
  }

  @Test
  void disallowedOrMissingTypesAreRejected() {
    assertThatThrownBy(() -> PoliticaArchivos.validarTipoMime("application/x-msdownload"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not allowed");
    assertThatThrownBy(() -> PoliticaArchivos.validarTipoMime("text/html"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not allowed");
    assertThatThrownBy(() -> PoliticaArchivos.validarTipoMime(null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("required");
    assertThatThrownBy(() -> PoliticaArchivos.validarTipoMime(" "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("1 to 200");
    assertThatThrownBy(() -> PoliticaArchivos.validarTipoMime("a".repeat(201)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("1 to 200");
    assertThat(PoliticaArchivos.normalizar(" APPLICATION/PDF ")).isEqualTo("application/pdf");
  }

  @Test
  void declaredSizeMustBePositiveAndWithinTheMaximum() {
    assertThat(PoliticaArchivos.validarTamano(1L)).isEqualTo(1L);
    assertThat(PoliticaArchivos.validarTamano(PoliticaArchivos.TAMANO_MAXIMO_BYTES))
        .isEqualTo(PoliticaArchivos.TAMANO_MAXIMO_BYTES);

    assertThatThrownBy(() -> PoliticaArchivos.validarTamano(0L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
    assertThatThrownBy(() -> PoliticaArchivos.validarTamano(-1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
    assertThatThrownBy(
            () -> PoliticaArchivos.validarTamano(PoliticaArchivos.TAMANO_MAXIMO_BYTES + 1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("maximum");
  }
}
