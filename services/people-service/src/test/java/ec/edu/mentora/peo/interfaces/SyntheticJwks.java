package ec.edu.mentora.peo.interfaces;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/** Local public keys and ephemeral synthetic signing keys for decoder tests. */
final class SyntheticJwks implements AutoCloseable {
  private final RSAKey trusted;
  private final RSAKey attacker;
  private final HttpServer server;

  SyntheticJwks() throws Exception {
    trusted = new RSAKeyGenerator(2048).keyID("synthetic").generate();
    attacker = new RSAKeyGenerator(2048).keyID("synthetic").generate();
    server =
        HttpServer.create(
            new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), 0), 0);
    byte[] jwks = new JWKSet(trusted.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
    server.createContext(
        "/jwks",
        exchange -> {
          exchange.sendResponseHeaders(200, jwks.length);
          try (var output = exchange.getResponseBody()) {
            output.write(jwks);
          }
        });
    server.start();
  }

  String uri() {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks";
  }

  String token(String kind) throws Exception {
    return SyntheticToken.signed(kind.equals("signature") ? attacker : trusted, kind);
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
