package ec.edu.mentora.aca.infrastructure.grpc;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/** Local HTTPS JWKS fixture. Restores the JVM HTTPS factory when closed. */
final class JwksLocalPrueba implements AutoCloseable {
  private final HttpsServer server;
  private final SSLSocketFactory anterior;
  private final SSLContext contextoAnterior;

  private JwksLocalPrueba(
      HttpsServer server, SSLSocketFactory anterior, SSLContext contextoAnterior) {
    this.server = server;
    this.anterior = anterior;
    this.contextoAnterior = contextoAnterior;
  }

  static JwksLocalPrueba iniciar(Path directorio, RSAPublicKey key) throws Exception {
    Files.createDirectories(directorio);
    CertificadoGrpcPrueba.generarCertificado(directorio);
    SSLContext ssl = ssl(directorio.resolve("prueba.p12"));
    HttpsServer server =
        HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.setHttpsConfigurator(new HttpsConfigurator(ssl));
    String jwks =
        "{\"keys\":[{\"kty\":\"RSA\",\"kid\":\"test\",\"alg\":\"RS256\",\"use\":\"sig\",\"n\":\""
            + numero(key.getModulus().toByteArray())
            + "\",\"e\":\""
            + numero(key.getPublicExponent().toByteArray())
            + "\"}]}";
    server.createContext(
        "/jwks",
        intercambio -> {
          byte[] cuerpo = jwks.getBytes(StandardCharsets.UTF_8);
          intercambio.getResponseHeaders().set("Content-Type", "application/json");
          intercambio.sendResponseHeaders(200, cuerpo.length);
          try (var salida = intercambio.getResponseBody()) {
            salida.write(cuerpo);
          }
        });
    SSLSocketFactory anterior = HttpsURLConnection.getDefaultSSLSocketFactory();
    SSLContext contextoAnterior = SSLContext.getDefault();
    SSLContext.setDefault(ssl);
    HttpsURLConnection.setDefaultSSLSocketFactory(ssl.getSocketFactory());
    try {
      server.start();
    } catch (RuntimeException error) {
      HttpsURLConnection.setDefaultSSLSocketFactory(anterior);
      SSLContext.setDefault(contextoAnterior);
      server.stop(0);
      throw error;
    }
    return new JwksLocalPrueba(server, anterior, contextoAnterior);
  }

  String url() {
    return "https://localhost:" + server.getAddress().getPort() + "/jwks";
  }

  @Override
  public void close() {
    server.stop(0);
    HttpsURLConnection.setDefaultSSLSocketFactory(anterior);
    SSLContext.setDefault(contextoAnterior);
  }

  private static SSLContext ssl(Path archivo) throws Exception {
    char[] password = "test-password".toCharArray();
    KeyStore almacen = KeyStore.getInstance("PKCS12");
    try (var entrada = Files.newInputStream(archivo)) {
      almacen.load(entrada, password);
    }
    KeyManagerFactory claves =
        KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    claves.init(almacen, password);
    TrustManagerFactory confianza =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
    confianza.init(almacen);
    SSLContext ssl = SSLContext.getInstance("TLS");
    ssl.init(claves.getKeyManagers(), confianza.getTrustManagers(), null);
    return ssl;
  }

  private static String numero(byte[] valor) {
    byte[] sinSigno =
        valor.length > 1 && valor[0] == 0
            ? java.util.Arrays.copyOfRange(valor, 1, valor.length)
            : valor;
    return Base64.getUrlEncoder().withoutPadding().encodeToString(sinSigno);
  }
}
