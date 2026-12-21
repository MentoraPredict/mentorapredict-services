package ec.edu.mentora.classroom.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.infrastructure.grpc.CanalesAsistenciaGrpc.Destino;
import io.grpc.ManagedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

@SuppressWarnings("unchecked")
class CanalesAsistenciaGrpcTest {

  private static final PropiedadesAsistenciaGrpc PROPIEDADES =
      new PropiedadesAsistenciaGrpc("fallback.internal", 9095, 5000);

  private final List<Destino> destinos = new ArrayList<>();
  private final List<ManagedChannel> creados = new ArrayList<>();
  private final CanalesAsistenciaGrpc.FabricaCanal fabrica =
      (host, puerto) -> {
        destinos.add(new Destino(host, puerto));
        ManagedChannel canal = mock(ManagedChannel.class);
        creados.add(canal);
        return canal;
      };

  @Test
  void resolvesTheGrpcPortFromEurekaMetadataAndReusesTheChannel() {
    DiscoveryClient descubrimiento = mock(DiscoveryClient.class);
    ServiceInstance instancia =
        instancia("10.0.1.7", 8080, Map.of("att-grpc-enabled", "true", "att-grpc-port", "9095"));
    when(descubrimiento.getInstances("attendance-service")).thenReturn(List.of(instancia));

    CanalesAsistenciaGrpc canales = canales(descubrimiento);

    assertThat(canales.canal()).isSameAs(canales.canal());
    assertThat(destinos).containsExactly(new Destino("10.0.1.7", 9095));
  }

  @Test
  void skipsDisabledAndMalformedInstances() {
    DiscoveryClient descubrimiento = mock(DiscoveryClient.class);
    ServiceInstance deshabilitada =
        instancia("10.0.0.1", 8080, Map.of("att-grpc-enabled", "false", "att-grpc-port", "9095"));
    ServiceInstance puertoInvalido =
        instancia("10.0.0.2", 8080, Map.of("att-grpc-port", "not-a-port"));
    ServiceInstance puertoFueraDeRango =
        instancia("10.0.0.3", 8080, Map.of("att-grpc-port", "70000"));
    ServiceInstance valida = instancia("10.0.0.4", 8080, Map.of("att-grpc-port", "9096"));
    when(descubrimiento.getInstances("attendance-service"))
        .thenReturn(List.of(deshabilitada, puertoInvalido, puertoFueraDeRango, valida));

    CanalesAsistenciaGrpc canales = canales(descubrimiento);

    canales.canal();
    assertThat(destinos).containsExactly(new Destino("10.0.0.4", 9096));
  }

  @Test
  void fallsBackWhenDiscoveryIsDisabled() {
    CanalesAsistenciaGrpc canales = canales(null);

    canales.canal();

    assertThat(destinos).containsExactly(new Destino("fallback.internal", 9095));
  }

  @Test
  void fallsBackWhenEurekaHasNoEligibleInstance() {
    DiscoveryClient descubrimiento = mock(DiscoveryClient.class);
    ServiceInstance deshabilitada =
        instancia("10.0.0.5", 8080, Map.of("att-grpc-enabled", "false", "att-grpc-port", "9095"));
    ServiceInstance sinMetadata = instancia("10.0.0.6", 8080, Map.of());
    when(descubrimiento.getInstances("attendance-service"))
        .thenReturn(List.of(deshabilitada, sinMetadata));

    CanalesAsistenciaGrpc canales = canales(descubrimiento);

    canales.canal();

    assertThat(destinos).containsExactly(new Destino("fallback.internal", 9095));
  }

  @Test
  void replacesAndGracefullyShutsDownTheChannelWhenTheInstanceChanges() {
    DiscoveryClient descubrimiento = mock(DiscoveryClient.class);
    ServiceInstance primera = instancia("10.0.0.8", 8080, Map.of("att-grpc-port", "9095"));
    ServiceInstance segunda = instancia("10.0.0.9", 8080, Map.of("att-grpc-port", "9095"));
    when(descubrimiento.getInstances("attendance-service"))
        .thenReturn(List.of(primera))
        .thenReturn(List.of(segunda));

    CanalesAsistenciaGrpc canales = canales(descubrimiento);

    ManagedChannel primero = canales.canal();
    ManagedChannel segundo = canales.canal();

    assertThat(segundo).isNotSameAs(primero);
    verify(primero).shutdown();
    assertThat(destinos)
        .containsExactly(new Destino("10.0.0.8", 9095), new Destino("10.0.0.9", 9095));
  }

  @Test
  void closeShutsDownTheActiveChannelOnlyOnce() {
    CanalesAsistenciaGrpc canales = canales(null);
    canales.canal();

    canales.close();
    canales.close();

    verify(creados.getFirst(), times(1)).shutdownNow();
  }

  private CanalesAsistenciaGrpc canales(DiscoveryClient descubrimiento) {
    ObjectProvider<DiscoveryClient> proveedor = mock(ObjectProvider.class);
    when(proveedor.getIfAvailable()).thenReturn(descubrimiento);
    return new CanalesAsistenciaGrpc(proveedor, PROPIEDADES, fabrica);
  }

  private static ServiceInstance instancia(String host, int port, Map<String, String> metadata) {
    ServiceInstance instancia = mock(ServiceInstance.class);
    when(instancia.getHost()).thenReturn(host);
    when(instancia.getPort()).thenReturn(port);
    when(instancia.getMetadata()).thenReturn(metadata);
    return instancia;
  }
}
