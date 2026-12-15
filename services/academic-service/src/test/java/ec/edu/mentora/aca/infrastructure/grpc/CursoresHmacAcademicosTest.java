package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CursoresHmacAcademicosTest {
  private static final SecureRandom ALEATORIO = new SecureRandom();

  @Test
  void vinculaCursorAlTenantConsultaYFiltro() {
    byte[] clave = new byte[32];
    ALEATORIO.nextBytes(clave);
    var cursores = new CursoresHmacAcademicos(clave);
    UUID tenant = UUID.randomUUID();
    UUID filtro = UUID.randomUUID();
    UUID ultimo = UUID.randomUUID();
    String token = cursores.emitir(tenant, "courses", Optional.of(filtro), ultimo);
    assertThat(cursores.verificar(token, tenant, "courses", Optional.of(filtro))).isEqualTo(ultimo);
    assertThatThrownBy(
            () -> cursores.verificar(token, UUID.randomUUID(), "courses", Optional.of(filtro)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> cursores.verificar(token, tenant, "groups", Optional.of(filtro)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> cursores.verificar(token, tenant, "courses", Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> cursores.verificar("x" + token, tenant, "courses", Optional.of(filtro)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rechazaClaveCortaYTokenMalformado() {
    assertThatThrownBy(() -> new CursoresHmacAcademicos(new byte[31]))
        .isInstanceOf(IllegalArgumentException.class);
    byte[] clave = new byte[32];
    ALEATORIO.nextBytes(clave);
    var cursores = new CursoresHmacAcademicos(clave);
    assertThatThrownBy(() -> cursores.verificar("x", UUID.randomUUID(), "levels", Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
