package ec.edu.mentora.peo.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import java.util.Base64;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.SecretsManagerException;

class ClavesSecretsManagerTest {
  private final SecretsManagerClient cliente = mock(SecretsManagerClient.class);
  private final DataSource fuente = mock(DataSource.class);
  private final UUID epoca = UUID.randomUUID();

  @Test
  void fallaCerradoYNoUsaUnaCopiaAntiguaDeLaAutoridad() {
    responder(estado(true, 1, epoca, new byte[32]));
    var gestor = new ClavesSecretsManager(cliente, fuente, "arn:test");
    assertThat(gestor.obtenerParaDescifrado(new ClaveId("sintetica", 1))).hasSize(32);
    responder(estado(false, 1, epoca, new byte[32]));
    assertThatThrownBy(gestor::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
    responder(estado(true, 1, UUID.randomUUID(), new byte[32]));
    assertThatThrownBy(gestor::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
    responder(estado(true, 2, epoca, new byte[32]));
    assertThatThrownBy(gestor::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
    byte[] otra = new byte[32];
    otra[0] = 1;
    responder(estado(true, 1, epoca, otra));
    assertThatThrownBy(gestor::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
    when(cliente.getSecretValue(any(GetSecretValueRequest.class)))
        .thenThrow(SecretsManagerException.builder().message("offline").build());
    assertThatThrownBy(gestor::reservarParaCifrado)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Key authority unavailable");
  }

  @Test
  void springActivaElProveedorSoloConConfiguracionExplicita() {
    responder(estado(true, 1, epoca, new byte[32]));
    try (var fabrica = org.mockito.Mockito.mockStatic(SecretsManagerClient.class);
        var contexto =
            new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
      fabrica.when(SecretsManagerClient::create).thenReturn(cliente);
      contexto
          .getEnvironment()
          .getPropertySources()
          .addFirst(
              new org.springframework.core.env.MapPropertySource(
                  "prueba",
                  java.util.Map.of(
                      "peo.crypto.aws.enabled", "true", "peo.crypto.aws.secret-arn", "arn:test")));
      contexto.registerBean(DataSource.class, () -> fuente);
      contexto.register(ConfiguracionCifradoAws.class);
      contexto.refresh();
      assertThat(contexto.getBean(GestorClaves.class)).isInstanceOf(ClavesSecretsManager.class);
      assertThat(contexto.getBean(CifradoPersonal.class)).isNotNull();
    }
  }

  @Test
  void springFallaSiLaAutoridadNoExiste() {
    when(cliente.getSecretValue(any(GetSecretValueRequest.class)))
        .thenThrow(SecretsManagerException.builder().message("offline").build());
    try (var fabrica = org.mockito.Mockito.mockStatic(SecretsManagerClient.class);
        var contexto =
            new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
      fabrica.when(SecretsManagerClient::create).thenReturn(cliente);
      contexto
          .getEnvironment()
          .getPropertySources()
          .addFirst(
              new org.springframework.core.env.MapPropertySource(
                  "prueba",
                  java.util.Map.of(
                      "peo.crypto.aws.enabled", "true", "peo.crypto.aws.secret-arn", "arn:test")));
      contexto.registerBean(DataSource.class, () -> fuente);
      contexto.register(ConfiguracionCifradoAws.class);
      assertThatThrownBy(contexto::refresh)
          .isInstanceOf(org.springframework.beans.BeansException.class);
    }
  }

  private void responder(String contenido) {
    when(cliente.getSecretValue(any(GetSecretValueRequest.class)))
        .thenReturn(GetSecretValueResponse.builder().secretString(contenido).build());
  }

  private static String estado(boolean habilitado, int version, UUID epoca, byte[] clave) {
    return ("{\"write_enabled\":%s,\"active_id\":\"sintetica\",\"active_version\":%d,"
            + "\"epoch\":\"%s\",\"max_encryptions\":10,\"keys\":{\"sintetica:%d\":\"%s\"}}")
        .formatted(habilitado, version, epoca, version, Base64.getEncoder().encodeToString(clave));
  }
}
