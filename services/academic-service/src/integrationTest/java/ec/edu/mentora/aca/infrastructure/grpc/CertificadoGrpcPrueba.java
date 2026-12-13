package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

final class CertificadoGrpcPrueba {
  private CertificadoGrpcPrueba() {}

  record Archivos(Path certificado, Path clave) {}

  static Archivos generarCertificado(Path directorio) throws Exception {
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
