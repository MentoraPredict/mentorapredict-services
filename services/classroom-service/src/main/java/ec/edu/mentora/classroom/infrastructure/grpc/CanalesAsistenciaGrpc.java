package ec.edu.mentora.classroom.infrastructure.grpc;

import io.grpc.ManagedChannel;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

/**
 * Resolves the attendance-service gRPC endpoint.
 *
 * <p>Eureka instances carry the gRPC port in their metadata because the registered HTTP port is the
 * actuator port. When Eureka is disabled or has no eligible attendance instance, the configured
 * fallback host and port are used. A channel is reused while the resolved endpoint stays the same
 * and replaced gracefully when it changes.
 */
final class CanalesAsistenciaGrpc implements AutoCloseable {

  static final String SERVICIO = "attendance-service";
  static final String METADATO_HABILITADO = "att-grpc-enabled";
  static final String METADATO_PUERTO = "att-grpc-port";

  private final ObjectProvider<DiscoveryClient> descubrimiento;
  private final PropiedadesAsistenciaGrpc propiedades;
  private final FabricaCanal fabrica;
  private final Object candado = new Object();
  private volatile CanalVigente vigente;

  CanalesAsistenciaGrpc(
      ObjectProvider<DiscoveryClient> descubrimiento,
      PropiedadesAsistenciaGrpc propiedades,
      FabricaCanal fabrica) {
    this.descubrimiento = descubrimiento;
    this.propiedades = propiedades;
    this.fabrica = fabrica;
  }

  ManagedChannel canal() {
    Destino destino = resolver();
    CanalVigente actual = vigente;
    if (actual != null && actual.destino().equals(destino)) {
      return actual.canal();
    }
    synchronized (candado) {
      actual = vigente;
      if (actual != null && actual.destino().equals(destino)) {
        return actual.canal();
      }
      ManagedChannel creado = fabrica.crear(destino.host(), destino.puerto());
      vigente = new CanalVigente(destino, creado);
      if (actual != null) {
        actual.canal().shutdown();
      }
      return creado;
    }
  }

  Destino resolver() {
    DiscoveryClient cliente = descubrimiento.getIfAvailable();
    if (cliente != null) {
      Destino destino = desdeEureka(cliente);
      if (destino != null) {
        return destino;
      }
    }
    return porDefecto();
  }

  private @Nullable Destino desdeEureka(DiscoveryClient cliente) {
    for (ServiceInstance instancia : cliente.getInstances(SERVICIO)) {
      Destino destino = destinoDe(instancia);
      if (destino != null) {
        return destino;
      }
    }
    return null;
  }

  private static @Nullable Destino destinoDe(ServiceInstance instancia) {
    Map<String, String> metadata = instancia.getMetadata();
    if (metadata == null) {
      return null;
    }
    String habilitado = metadata.get(METADATO_HABILITADO);
    if (habilitado != null && !Boolean.parseBoolean(habilitado)) {
      return null;
    }
    String puertoTexto = metadata.get(METADATO_PUERTO);
    String host = instancia.getHost();
    if (puertoTexto == null || puertoTexto.isBlank() || host.isBlank()) {
      return null;
    }
    try {
      int puerto = Integer.parseInt(puertoTexto.trim());
      if (puerto >= 1 && puerto <= 65535) {
        return new Destino(host, puerto);
      }
    } catch (NumberFormatException ignorada) {
      // An instance with malformed metadata is skipped; another replica or the fallback is used.
    }
    return null;
  }

  private Destino porDefecto() {
    return new Destino(propiedades.host(), propiedades.port());
  }

  @Override
  public void close() {
    synchronized (candado) {
      CanalVigente actual = vigente;
      vigente = null;
      if (actual != null) {
        actual.canal().shutdownNow();
      }
    }
  }

  @FunctionalInterface
  interface FabricaCanal {
    ManagedChannel crear(String host, int puerto);
  }

  record Destino(String host, int puerto) {}

  private record CanalVigente(Destino destino, ManagedChannel canal) {}
}
