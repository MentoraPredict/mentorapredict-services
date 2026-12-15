package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

/** Reserves an encryption use in an independent committed database transaction. */
public final class ClavesPostgres implements GestorClaves {
  public record Configuracion(
      Path directorio, ClaveId activa, Set<ClaveId> permitidas, UUID epoca, long limite) {
    public Configuracion {
      permitidas = Set.copyOf(permitidas);
    }
  }

  private final DataSource fuente;
  private final Path directorio;
  private final ClaveId activa;
  private final Set<ClaveId> permitidas;
  private final UUID epoca;
  private final long limite;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "The managed DataSource is shared intentionally.")
  public ClavesPostgres(DataSource fuente, Configuracion configuracion) {
    Path directorio = configuracion.directorio();
    ClaveId activa = configuracion.activa();
    Set<ClaveId> permitidas = configuracion.permitidas();
    UUID epoca = configuracion.epoca();
    long limite = configuracion.limite();
    if (!directorio.isAbsolute()
        || !permitidas.contains(activa)
        || epoca == null
        || limite < 1
        || limite > 1_000_000) {
      throw new IllegalArgumentException("Invalid key configuration");
    }
    this.fuente = java.util.Objects.requireNonNull(fuente);
    this.directorio = directorio.normalize();
    this.activa = activa;
    this.permitidas = Set.copyOf(permitidas);
    this.epoca = epoca;
    this.limite = limite;
    for (ClaveId clave : this.permitidas) {
      Arrays.fill(ClavesLocales.leerClave(this.directorio, clave), (byte) 0);
    }
  }

  @Override
  public ClaveId activa() {
    return activa;
  }

  @Override
  public byte[] reservarParaCifrado() {
    byte[] clave = ClavesLocales.leerClave(directorio, activa);
    try {
      reservar();
      return clave;
    } catch (RuntimeException failure) {
      Arrays.fill(clave, (byte) 0);
      throw failure;
    }
  }

  private void reservar() {
    reservar(fuente, activa, epoca, limite);
  }

  static void reservar(DataSource fuente, ClaveId activa, UUID epoca, long limite) {
    try (Connection conexion = fuente.getConnection()) {
      if (!conexion.getAutoCommit()) {
        throw new IllegalStateException("Independent connection required");
      }
      conexion.setAutoCommit(false);
      try (var seguridad = conexion.createStatement()) {
        seguridad.execute("SET LOCAL synchronous_commit = on");
      }
      try (var consulta = conexion.prepareStatement("SELECT peo_reservar_uso_clave(?, ?, ?, ?)")) {
        consulta.setString(1, activa.id());
        consulta.setInt(2, activa.version());
        consulta.setObject(3, epoca);
        consulta.setLong(4, limite);
        try (var filas = consulta.executeQuery()) {
          if (!filas.next() || !filas.getBoolean(1)) {
            throw new IllegalStateException("Key usage unavailable or exhausted");
          }
        }
      }
      conexion.commit();
    } catch (SQLException failure) {
      throw new IllegalStateException("Key usage unavailable");
    }
  }

  @Override
  public byte[] obtenerParaDescifrado(ClaveId referencia) {
    if (!permitidas.contains(referencia)) {
      throw new IllegalArgumentException("Key unavailable");
    }
    return ClavesLocales.leerClave(directorio, referencia);
  }
}
