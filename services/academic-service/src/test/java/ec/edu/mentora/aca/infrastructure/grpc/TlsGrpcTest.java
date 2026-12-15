package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.health.v1.HealthCheckRequest;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.health.v1.HealthGrpc;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.protobuf.services.HealthStatusManager;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TlsGrpcTest {
  @Test
  void aceptaTlsConCertificadoDePruebaYRechazaTextoPlano(@TempDir Path directorio)
      throws Exception {
    var archivos = generarCertificado(directorio);
    var health = new HealthStatusManager();
    health.setStatus("", ServingStatus.SERVING);
    Server server =
        NettyServerBuilder.forAddress(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
            .useTransportSecurity(archivos.certificado().toFile(), archivos.clave().toFile())
            .addService(health.getHealthService())
            .build()
            .start();
    var direccion = new InetSocketAddress(InetAddress.getLoopbackAddress(), server.getPort());
    ManagedChannel seguro =
        NettyChannelBuilder.forAddress(direccion)
            .overrideAuthority("localhost")
            .sslContext(
                GrpcSslContexts.forClient().trustManager(archivos.certificado().toFile()).build())
            .build();
    ManagedChannel inseguro = NettyChannelBuilder.forAddress(direccion).usePlaintext().build();
    try {
      assertThat(
              HealthGrpc.newBlockingStub(seguro)
                  .withDeadlineAfter(5, TimeUnit.SECONDS)
                  .check(HealthCheckRequest.getDefaultInstance())
                  .getStatus())
          .isEqualTo(ServingStatus.SERVING);
      assertThatThrownBy(
              () ->
                  HealthGrpc.newBlockingStub(inseguro)
                      .withDeadlineAfter(5, TimeUnit.SECONDS)
                      .check(HealthCheckRequest.getDefaultInstance()))
          .isInstanceOf(io.grpc.StatusRuntimeException.class);
    } finally {
      seguro.shutdownNow();
      inseguro.shutdownNow();
      server.shutdownNow();
      assertThat(seguro.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
      assertThat(inseguro.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
      assertThat(server.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  private record Archivos(Path certificado, Path clave) {}

  private static Archivos generarCertificado(Path directorio) throws Exception {
    Path archivo = directorio.resolve("prueba.p12");
    ejecutarKeytool(archivo);
    KeyStore almacen = KeyStore.getInstance("PKCS12");
    try (var entrada = Files.newInputStream(archivo)) {
      almacen.load(entrada, "test-password".toCharArray());
    }
    Path certificado = directorio.resolve("cert.pem");
    Path clave = directorio.resolve("key.pem");
    escribirPem(certificado, "CERTIFICATE", almacen.getCertificate("prueba").getEncoded());
    escribirPem(
        clave, "PRIVATE KEY", almacen.getKey("prueba", "test-password".toCharArray()).getEncoded());
    return new Archivos(certificado, clave);
  }

  private static void ejecutarKeytool(Path archivo) throws Exception {
    Path bin = Path.of(System.getProperty("java.home"), "bin");
    Path keytool =
        bin.resolve(
            System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool");
    Process proceso =
        new ProcessBuilder(
                keytool.toString(),
                "-genkeypair",
                "-alias",
                "prueba",
                "-keyalg",
                "RSA",
                "-keysize",
                "2048",
                "-dname",
                "CN=localhost",
                "-ext",
                "SAN=dns:localhost",
                "-validity",
                "1",
                "-storetype",
                "PKCS12",
                "-keystore",
                archivo.toString(),
                "-storepass",
                "test-password",
                "-keypass",
                "test-password",
                "-noprompt")
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start();
    if (!proceso.waitFor(20, TimeUnit.SECONDS)) {
      proceso.destroyForcibly();
      throw new IllegalStateException("Test certificate generation timed out");
    }
    assertThat(proceso.exitValue()).isZero();
  }

  private static void escribirPem(Path destino, String tipo, byte[] datos) throws Exception {
    String cuerpo = Base64.getMimeEncoder(64, new byte[] {10}).encodeToString(datos);
    Files.writeString(
        destino, "-----BEGIN " + tipo + "-----\n" + cuerpo + "\n-----END " + tipo + "-----\n");
  }
}
