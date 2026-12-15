package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Base64;
import java.util.Set;

/** Local-only provider. Files and counters must be provisioned and backed up externally. */
public final class ClavesLocales implements GestorClaves {
  public record Directorios(Path claves, Path usos) {}

  private final Path directorio;
  private final Path directorioUsos;
  private final ClaveId activa;
  private final Set<ClaveId> permitidas;
  private final long limite;
  private boolean contadorInseguro;

  public ClavesLocales(Path directorio, ClaveId activa, Set<ClaveId> permitidas, long limite) {
    this(new Directorios(directorio, directorio), activa, permitidas, limite);
  }

  public ClavesLocales(Directorios rutas, ClaveId activa, Set<ClaveId> permitidas, long limite) {
    Path directorio = rutas.claves();
    Path directorioUsos = rutas.usos();
    if (!directorio.isAbsolute()
        || !directorioUsos.isAbsolute()
        || limite < 1
        || limite > 1_000_000
        || !permitidas.contains(activa)) {
      throw new IllegalArgumentException("Invalid local key configuration");
    }
    this.directorio = directorio.normalize();
    this.directorioUsos = directorioUsos.normalize();
    this.activa = activa;
    this.permitidas = Set.copyOf(permitidas);
    this.limite = limite;
    for (ClaveId clave : this.permitidas) {
      java.util.Arrays.fill(leerClave(clave), (byte) 0);
    }
    verificarUso(false);
  }

  @Override
  public ClaveId activa() {
    return activa;
  }

  @Override
  public byte[] reservarParaCifrado() {
    byte[] clave = leerClave(activa);
    try {
      verificarUso(true);
      return clave;
    } catch (RuntimeException failure) {
      java.util.Arrays.fill(clave, (byte) 0);
      throw failure;
    }
  }

  @Override
  public byte[] obtenerParaDescifrado(ClaveId referencia) {
    if (!permitidas.contains(referencia)) {
      throw new IllegalArgumentException("Key unavailable");
    }
    return leerClave(referencia);
  }

  private Path ruta(ClaveId referencia, String extension) {
    if (!referencia.id().matches("[A-Za-z0-9_-]{1,64}")) {
      throw new IllegalArgumentException("Invalid key reference");
    }
    Path base = extension.equals(".usage") ? directorioUsos : directorio;
    return base.resolve(referencia.id() + "." + referencia.version() + extension);
  }

  private static void validarArchivo(Path archivo) {
    try {
      if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS)) {
        throw new IllegalStateException("Key storage unavailable");
      }
      Set<PosixFilePermission> permisos =
          Files.getPosixFilePermissions(archivo, LinkOption.NOFOLLOW_LINKS);
      if (permisos.stream()
          .anyMatch(p -> p.name().startsWith("GROUP_") || p.name().startsWith("OTHERS_"))) {
        throw new IllegalStateException("Key storage unavailable");
      }
    } catch (IOException | UnsupportedOperationException failure) {
      throw new IllegalStateException("Key storage unavailable");
    }
  }

  private byte[] leerClave(ClaveId referencia) {
    return leerClave(directorio, referencia);
  }

  static byte[] leerClave(Path directorio, ClaveId referencia) {
    if (!referencia.id().matches("[A-Za-z0-9_-]{1,64}")) {
      throw new IllegalArgumentException("Invalid key reference");
    }
    Path archivo = directorio.resolve(referencia.id() + "." + referencia.version() + ".key");
    validarArchivo(archivo);
    try {
      if (Files.size(archivo) > 128) {
        throw new IllegalStateException("Key storage unavailable");
      }
      byte[] encoded = Files.readAllBytes(archivo);
      if (encoded.length > 128) {
        throw new IllegalStateException("Key storage unavailable");
      }
      byte[] clave =
          Base64.getDecoder().decode(new String(encoded, StandardCharsets.US_ASCII).strip());
      java.util.Arrays.fill(encoded, (byte) 0);
      if (clave.length != 32) {
        java.util.Arrays.fill(clave, (byte) 0);
        throw new IllegalStateException("Key storage unavailable");
      }
      return clave;
    } catch (IOException | IllegalArgumentException failure) {
      throw new IllegalStateException("Key storage unavailable");
    }
  }

  private void verificarUso(boolean reservar) {
    synchronized (ClavesLocales.class) {
      verificarUsoConBloqueo(reservar);
    }
  }

  private void verificarUsoConBloqueo(boolean reservar) {
    if (contadorInseguro) {
      throw new IllegalStateException("Key usage unavailable");
    }
    Path archivo = ruta(activa, ".usage");
    validarArchivo(archivo);
    try (FileChannel canal =
            FileChannel.open(
                archivo,
                StandardOpenOption.READ,
                StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
        var bloqueo = canal.lock()) {
      if (!bloqueo.isValid()) {
        throw new IllegalStateException("Key usage unavailable");
      }
      long usos = leerUsos(canal);
      if (reservar && usos >= limite) {
        throw new IllegalStateException("Key usage limit reached");
      }
      if (!reservar) {
        return;
      }
      canal.position(canal.size());
      ByteBuffer datos = ByteBuffer.wrap(new byte[] {'1'});
      while (datos.hasRemaining()) {
        canal.write(datos);
      }
      canal.force(true);
    } catch (IOException failure) {
      contadorInseguro = true;
      throw new IllegalStateException("Key usage unavailable");
    }
  }

  private long leerUsos(FileChannel canal) throws IOException {
    if (canal.size() < 1 || canal.size() > limite + 1) {
      throw new IllegalStateException("Key usage unavailable");
    }
    ByteBuffer contenido = ByteBuffer.allocate((int) canal.size());
    while (contenido.hasRemaining() && canal.read(contenido) >= 0) {}
    String valor = new String(contenido.array(), StandardCharsets.US_ASCII);
    if (!valor.matches("0[1]*")) {
      throw new IllegalStateException("Key usage unavailable");
    }
    return valor.length() - 1L;
  }
}
