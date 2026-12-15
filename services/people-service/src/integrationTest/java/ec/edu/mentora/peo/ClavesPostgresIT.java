package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.infrastructure.crypto.CifradoPersonal;
import ec.edu.mentora.peo.infrastructure.crypto.ClavesPostgres;
import ec.edu.mentora.peo.infrastructure.crypto.ClavesSecretsManager;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Contexto;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.DriverManager;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=12")
class ClavesPostgresIT {
  private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

  private record Caso(ClaveId id, String material, Contexto contexto, String sobre) {}

  @Autowired private DataSource fuente;
  @Autowired private TransactionTemplate transaccion;

  @TempDir
  @SuppressWarnings("NullAway")
  private Path claves;

  @Test
  void autoridadExternaBloqueaEscriturasYPermiteRotacion() throws Exception {
    var id = new ClaveId("aws" + UUID.randomUUID().toString().replace("-", ""), 1);
    UUID epoca = UUID.randomUUID();
    insertar(id, epoca, 2);
    byte[] material = new byte[32];
    RANDOM.nextBytes(material);
    var cliente =
        org.mockito.Mockito.mock(
            software.amazon.awssdk.services.secretsmanager.SecretsManagerClient.class);
    String abierto = estado(id, epoca, material, true);
    responder(cliente, abierto);
    var gestor = new ClavesSecretsManager(cliente, fuente, "arn:test");
    var cifrado = new CifradoPersonal(gestor);
    var contexto = new Contexto(UUID.randomUUID(), UUID.randomUUID(), "persona");
    byte[] sobre = cifrado.sellar(new byte[] {7}, contexto);
    assertThat(cifrado.abrir(sobre, contexto)).containsExactly(7);
    responder(cliente, estado(id, epoca, material, false));
    assertThatThrownBy(() -> cifrado.sellar(new byte[] {8}, contexto))
        .isInstanceOf(IllegalStateException.class);
    assertThat(cifrado.abrir(sobre, contexto)).containsExactly(7);
    probarRotacionAws(
        cliente,
        new Caso(
            id,
            Base64.getEncoder().encodeToString(material),
            contexto,
            Base64.getEncoder().encodeToString(sobre)));
    java.util.Arrays.fill(material, (byte) 0);
  }

  private void probarRotacionAws(
      software.amazon.awssdk.services.secretsmanager.SecretsManagerClient cliente, Caso caso)
      throws Exception {
    ClaveId id = caso.id();
    var nueva = new ClaveId(id.id(), 2);
    UUID nuevaEpoca = UUID.randomUUID();
    insertar(nueva, nuevaEpoca, 2);
    byte[] nuevaClave = new byte[32];
    RANDOM.nextBytes(nuevaClave);
    String rotada =
        ("{\"write_enabled\":true,\"active_id\":\"%s\",\"active_version\":2,\"epoch\":\"%s\","
                + "\"max_encryptions\":2,\"keys\":{\"%s:1\":\"%s\",\"%s:2\":\"%s\"}}")
            .formatted(
                id.id(),
                nuevaEpoca,
                id.id(),
                caso.material(),
                id.id(),
                Base64.getEncoder().encodeToString(nuevaClave));
    responder(cliente, rotada);
    var despues = new CifradoPersonal(new ClavesSecretsManager(cliente, fuente, "arn:test"));
    assertThat(despues.abrir(Base64.getDecoder().decode(caso.sobre()), caso.contexto()))
        .containsExactly(7);
    assertThat(despues.abrir(despues.sellar(new byte[] {9}, caso.contexto()), caso.contexto()))
        .containsExactly(9);
    java.util.Arrays.fill(nuevaClave, (byte) 0);
  }

  private static void responder(
      software.amazon.awssdk.services.secretsmanager.SecretsManagerClient cliente, String valor) {
    org.mockito.Mockito.when(
            cliente.getSecretValue(
                org.mockito.ArgumentMatchers.any(
                    software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest
                        .class)))
        .thenReturn(
            software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse.builder()
                .secretString(valor)
                .build());
  }

  private static String estado(ClaveId id, UUID epoca, byte[] material, boolean abierto) {
    return ("{\"write_enabled\":%s,\"active_id\":\"%s\",\"active_version\":%d,\"epoch\":\"%s\","
            + "\"max_encryptions\":2,\"keys\":{\"%s:%d\":\"%s\"}}")
        .formatted(
            abierto,
            id.id(),
            id.version(),
            epoca,
            id.id(),
            id.version(),
            Base64.getEncoder().encodeToString(material));
  }

  @Test
  void concurrenciaLimiteRollbackYRecuperacion() throws Exception {
    var id = new ClaveId("prueba" + UUID.randomUUID().toString().replace("-", ""), 1);
    var epoca = UUID.randomUUID();
    crearClave(id);
    var gestor = gestor(id, Set.of(id), epoca, 8);
    assertThatThrownBy(gestor::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
    insertar(id, epoca, 8);
    try (var conexion = fuente.getConnection();
        var consulta = conexion.createStatement()) {
      assertThatThrownBy(() -> consulta.executeUpdate("UPDATE peo_clave_uso SET usos = 0"))
          .isInstanceOf(java.sql.SQLException.class);
    }
    var contexto = new Contexto(UUID.randomUUID(), UUID.randomUUID(), "persona");
    byte[] anterior = new CifradoPersonal(gestor).sellar(new byte[] {3}, contexto);
    probarConcurrencia(gestor);
    probarRotacion(id, epoca, contexto, anterior);
  }

  private void probarConcurrencia(ClavesPostgres gestor) throws Exception {
    try (var pool = Executors.newFixedThreadPool(8)) {
      var tareas =
          java.util.stream.IntStream.range(0, 16)
              .<java.util.concurrent.Callable<Boolean>>mapToObj(
                  i ->
                      () -> {
                        try {
                          java.util.Arrays.fill(gestor.reservarParaCifrado(), (byte) 0);
                          return true;
                        } catch (IllegalStateException rechazado) {
                          return false;
                        }
                      })
              .toList();
      long exitos = 0;
      for (var resultado : pool.invokeAll(tareas)) {
        if (resultado.get()) {
          exitos++;
        }
      }
      assertThat(exitos).isEqualTo(7);
    }
    assertThatThrownBy(gestor::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
  }

  private void probarRotacion(ClaveId id, UUID epoca, Contexto contexto, byte[] anterior)
      throws Exception {
    var otra = new ClaveId(id.id(), 2);
    crearClave(otra);
    UUID nuevaEpoca = UUID.randomUUID();
    insertar(otra, nuevaEpoca, 3);
    var nuevo = gestor(otra, Set.of(id, otra), nuevaEpoca, 3);
    var actual = new CifradoPersonal(nuevo);
    assertThat(actual.abrir(anterior, contexto)).containsExactly(3);
    transaccion.executeWithoutResult(
        estado -> {
          nuevo.reservarParaCifrado();
          estado.setRollbackOnly();
        });
    byte[] sobre = actual.sellar(new byte[] {1}, contexto);
    assertThat(actual.abrir(sobre, contexto)).containsExactly(1);
    assertThat(
            actual.abrir(
                new CifradoPersonal(gestor(otra, Set.of(id, otra), nuevaEpoca, 3))
                    .sellar(new byte[] {2}, contexto),
                contexto))
        .containsExactly(2);
    assertThatThrownBy(nuevo::reservarParaCifrado).isInstanceOf(IllegalStateException.class);
    var epocaIncorrecta = gestor(otra, Set.of(id, otra), epoca, 3);
    assertThatThrownBy(epocaIncorrecta::reservarParaCifrado)
        .isInstanceOf(IllegalStateException.class);
  }

  private ClavesPostgres gestor(ClaveId id, Set<ClaveId> permitidas, UUID epoca, long limite) {
    return new ClavesPostgres(
        fuente, new ClavesPostgres.Configuracion(claves, id, permitidas, epoca, limite));
  }

  private void crearClave(ClaveId id) throws Exception {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    Path archivo = claves.resolve(id.id() + "." + id.version() + ".key");
    Files.writeString(archivo, Base64.getEncoder().encodeToString(bytes));
    java.util.Arrays.fill(bytes, (byte) 0);
    Files.setPosixFilePermissions(archivo, PosixFilePermissions.fromString("rw-------"));
  }

  @SuppressFBWarnings(
      value = "DMI_CONSTANT_DB_PASSWORD",
      justification = "Credential belongs only to the ephemeral test database.")
  private void insertar(ClaveId id, UUID epoca, int limite) throws Exception {
    String url;
    try (var conexion = fuente.getConnection()) {
      url = conexion.getMetaData().getURL();
    }
    try (var admin = DriverManager.getConnection(url, "peo_migrator", "peo_migrator");
        var sentencia =
            admin.prepareStatement("insert into peo_clave_uso values (?, ?, ?, 0, ?, true)")) {
      sentencia.setString(1, id.id());
      sentencia.setInt(2, id.version());
      sentencia.setObject(3, epoca);
      sentencia.setInt(4, limite);
      sentencia.executeUpdate();
    }
  }
}
