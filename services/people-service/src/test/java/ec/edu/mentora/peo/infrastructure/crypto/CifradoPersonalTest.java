package ec.edu.mentora.peo.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Contexto;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CifradoPersonalTest {
  private static final SecureRandom RANDOM = new SecureRandom();
  @TempDir private Path directorio;
  private final ClaveId uno = new ClaveId("test", 1);
  private final ClaveId dos = new ClaveId("test", 2);
  private final Contexto contexto = new Contexto(UUID.randomUUID(), UUID.randomUUID(), "persona");

  @Test
  void autenticaSobreRechazaAlteracionesYLeeVersionAnterior() throws Exception {
    preparar(uno);
    preparar(dos);
    var anterior = new CifradoPersonal(new ClavesLocales(directorio, uno, Set.of(uno, dos), 3));
    byte[] original = {1, 2, 3};
    byte[] sobre = anterior.sellar(original, contexto);
    var actual = new CifradoPersonal(new ClavesLocales(directorio, dos, Set.of(uno, dos), 3));
    assertThat(actual.abrir(sobre, contexto)).isEqualTo(original);
    byte[] nuevo = actual.sellar(original, contexto);
    assertThat(actual.abrir(nuevo, contexto)).isEqualTo(original);
    nuevo[nuevo.length - 1] ^= 1;
    assertThatThrownBy(() -> actual.abrir(nuevo, contexto))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                actual.abrir(
                    sobre, new Contexto(UUID.randomUUID(), contexto.registro(), "persona")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> actual.abrir(Arrays.copyOf(sobre, sobre.length - 1), contexto))
        .isInstanceOf(IllegalArgumentException.class);
    byte[] adicional = Arrays.copyOf(sobre, sobre.length + 1);
    assertThatThrownBy(() -> actual.abrir(adicional, contexto))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void limitePersisteYFallaCerradoSinContador() throws Exception {
    preparar(uno);
    var servicio = new CifradoPersonal(new ClavesLocales(directorio, uno, Set.of(uno), 1));
    servicio.sellar(new byte[] {1}, contexto);
    var reiniciado = new CifradoPersonal(new ClavesLocales(directorio, uno, Set.of(uno), 1));
    assertThatThrownBy(() -> reiniciado.sellar(new byte[] {1}, contexto))
        .isInstanceOf(IllegalStateException.class);
    Files.delete(directorio.resolve("test.1.usage"));
    assertThatThrownBy(() -> new ClavesLocales(directorio, uno, Set.of(uno), 1))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void reservasConcurrentesNoSobrepasanElLimite() throws Exception {
    preparar(uno);
    var proveedor = new ClavesLocales(directorio, uno, Set.of(uno), 20);
    try (var pool = Executors.newFixedThreadPool(8)) {
      var tareas =
          java.util.stream.IntStream.range(0, 40)
              .<java.util.concurrent.Callable<Boolean>>mapToObj(
                  i ->
                      () -> {
                        try {
                          Arrays.fill(proveedor.reservarParaCifrado(), (byte) 0);
                          return true;
                        } catch (IllegalStateException limite) {
                          return false;
                        }
                      })
              .toList();
      var resultados = pool.invokeAll(tareas);
      long exitos = 0;
      for (var resultado : resultados) {
        if (resultado.get()) {
          exitos++;
        }
      }
      assertThat(exitos).isEqualTo(20);
      assertThat(Files.readString(directorio.resolve("test.1.usage"))).hasSize(21);
    }
  }

  @Test
  void separaDirectorioDeClavesYContadores() throws Exception {
    preparar(uno);
    Path usos = Files.createDirectory(directorio.resolve("usos"));
    Files.move(directorio.resolve("test.1.usage"), usos.resolve("test.1.usage"));
    var proveedor =
        new ClavesLocales(new ClavesLocales.Directorios(directorio, usos), uno, Set.of(uno), 1);
    var servicio = new CifradoPersonal(proveedor);
    byte[] resultado = servicio.sellar(new byte[] {1}, contexto);
    assertThat(servicio.abrir(resultado, contexto)).containsExactly(1);
    assertThat(Files.readString(usos.resolve("test.1.usage"))).isEqualTo("01");
  }

  private void preparar(ClaveId id) throws Exception {
    assumeTrue(Files.getFileStore(directorio).supportsFileAttributeView("posix"));
    byte[] clave = new byte[32];
    RANDOM.nextBytes(clave);
    Path archivo = directorio.resolve(id.id() + "." + id.version() + ".key");
    Files.writeString(archivo, Base64.getEncoder().encodeToString(clave));
    Files.setPosixFilePermissions(archivo, PosixFilePermissions.fromString("rw-------"));
    Path usos = directorio.resolve(id.id() + "." + id.version() + ".usage");
    Files.writeString(usos, "0");
    Files.setPosixFilePermissions(usos, PosixFilePermissions.fromString("rw-------"));
  }
}
