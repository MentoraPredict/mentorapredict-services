package ec.edu.mentora.peo.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Contexto;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Sobre;
import java.security.SecureRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SobreAesGcmTest {
  private static final SecureRandom RANDOM = new SecureRandom();
  private final SobreAesGcm cifrador = new SobreAesGcm();
  private final byte[] clave = clave();
  private final ClaveId id = new ClaveId("synthetic", 1);
  private final Contexto contexto = new Contexto(UUID.randomUUID(), UUID.randomUUID(), "persona");
  private final byte[] texto = {1, 2, 3};

  @Test
  void autenticaContextoYMetadatos() {
    Sobre sobre = cifrador.sellar(texto, clave, id, contexto);
    assertThat(cifrador.abrir(sobre, clave, contexto)).isEqualTo(texto);
    assertThat(sobre.nonce()).hasSize(12);
    assertThat(sobre.cifrado()).hasSize(texto.length + 16);
    rechazar(sobre, clave(), contexto);
    rechazar(sobre, clave, new Contexto(UUID.randomUUID(), contexto.registro(), "persona"));
    rechazar(sobre, clave, new Contexto(contexto.tenant(), UUID.randomUUID(), "persona"));
    rechazar(sobre, clave, new Contexto(contexto.tenant(), contexto.registro(), "otro"));
    rechazar(
        new Sobre(1, new ClaveId(id.id(), 2), sobre.nonce(), sobre.cifrado()), clave, contexto);
    rechazar(new Sobre(1, new ClaveId("otra", 1), sobre.nonce(), sobre.cifrado()), clave, contexto);
  }

  @Test
  void detectaModificacionDeNonceCifradoYTag() {
    Sobre sobre = cifrador.sellar(texto, clave, id, contexto);
    byte[] nonce = sobre.nonce();
    nonce[0] ^= 1;
    rechazar(new Sobre(1, id, nonce, sobre.cifrado()), clave, contexto);
    byte[] cifrado = sobre.cifrado();
    cifrado[0] ^= 1;
    rechazar(new Sobre(1, id, sobre.nonce(), cifrado), clave, contexto);
    cifrado = sobre.cifrado();
    cifrado[cifrado.length - 1] ^= 1;
    rechazar(new Sobre(1, id, sobre.nonce(), cifrado), clave, contexto);
    assertThat(cifrador.abrir(sobre, clave, contexto)).isEqualTo(texto);
  }

  @Test
  void nonceNuevoYValidacionDelFormato() {
    Sobre primero = cifrador.sellar(texto, clave, id, contexto);
    Sobre segundo = cifrador.sellar(texto, clave, id, contexto);
    assertThat(primero.nonce()).isNotEqualTo(segundo.nonce());
    assertThatThrownBy(() -> new Sobre(2, id, primero.nonce(), primero.cifrado()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Sobre(1, id, new byte[11], primero.cifrado()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Sobre(1, id, primero.nonce(), new byte[15]))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rotaConClavesExternasYConservaLecturaAnterior() {
    byte[] nueva = clave();
    Sobre anterior = cifrador.sellar(texto, clave, id, contexto);
    Sobre actualizado = cifrador.sellar(texto, nueva, new ClaveId(id.id(), 2), contexto);
    assertThat(cifrador.abrir(anterior, clave, contexto)).isEqualTo(texto);
    assertThat(cifrador.abrir(actualizado, nueva, contexto)).isEqualTo(texto);
    rechazar(anterior, nueva, contexto);
    rechazar(actualizado, clave, contexto);
    assertThat(actualizado.clave().version()).isEqualTo(2);
    assertThatThrownBy(() -> cifrador.sellar(texto, new byte[16], id, contexto))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private void rechazar(Sobre sobre, byte[] key, Contexto ctx) {
    assertThatThrownBy(() -> cifrador.abrir(sobre, key, ctx))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Envelope cannot be authenticated")
        .hasNoCause();
  }

  private static byte[] clave() {
    byte[] valor = new byte[32];
    RANDOM.nextBytes(valor);
    return valor;
  }
}
