package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsServer;
import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.peo.application.port.out.AcademiaException;
import ec.edu.mentora.peo.infrastructure.academia.AcademiaGrpcAdapter;
import ec.edu.mentora.peo.interfaces.AcademicoController;
import ec.edu.mentora.peo.interfaces.DecoderPeoPrueba;
import ec.edu.mentora.peo.interfaces.ManejadorErroresAcademicos;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import javax.net.ssl.SSLContext;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Test-only HTTPS facade: no fixture security or credentials are in the production runtime. */
@ResourceLock("aca-jwks-https-default-factory")
class PeoAcaHttpsIT extends BaseGrpcPostgresIT {
  private @Nullable JwksLocalPrueba jwks;
  private @Nullable JwtDecoder peoDecoder;
  private @Nullable HttpsServer rest;
  private @Nullable SSLContext restTls;
  private String autorizado = "";
  private String denegado = "";
  private String otroTenant = "";
  private String tenantDesconocido = "";
  private String expirado = "";

  @Override
  InterceptorAcademicoGrpc seguridad(UUID a, UUID b, Path temp) throws Exception {
    var generador = KeyPairGenerator.getInstance("RSA");
    generador.initialize(2048);
    var clave = generador.generateKeyPair();
    var local = JwksLocalPrueba.iniciar(temp.resolve("jwks"), (RSAPublicKey) clave.getPublic());
    jwks = local;
    String issuer = "https://issuer.example.test";
    String audience = "aca-test";
    peoDecoder = DecoderPeoPrueba.crear(issuer, local.url(), audience);
    var decoder = new ConfiguracionSeguridadAcademica().decoderAcademico(issuer, local.url(), audience);
    Set<UUID> tenants = Set.of(a, b);
    PoliticaAutorizacionAcademica politica =
        (metodo, sujeto, tid, roles) ->
            metodo.endsWith("/GetPeriod")
                && sujeto.equals("actor")
                && tenants.contains(tid)
                && roles.contains("AUTORIZADO");
    autorizado = JwtJwksPostgresIT.tokenConRol(clave, a, "AUTORIZADO");
    denegado = JwtJwksPostgresIT.tokenConRol(clave, a, "SIN_PERMISO");
    otroTenant = JwtJwksPostgresIT.tokenConRol(clave, b, "AUTORIZADO");
    tenantDesconocido = JwtJwksPostgresIT.tokenConRol(clave, UUID.randomUUID(), "AUTORIZADO");
    expirado = JwtJwksPostgresIT.token(clave, a, audience, Instant.now().minusSeconds(120).getEpochSecond());
    // Fixture setup creates data through the same authenticated ACA boundary.
    PoliticaAutorizacionAcademica conPreparacion =
        (metodo, sujeto, tid, roles) ->
            politica.permite(metodo, sujeto, tid, roles)
                || (metodo.endsWith("/CreatePeriod")
                    && sujeto.equals("actor") && tid.equals(a) && roles.contains("AUTORIZADO"));
    return new InterceptorAcademicoGrpc(new SeguridadJwtAcademica(decoder, conPreparacion));
  }

  @BeforeEach
  void iniciarRest(@TempDir Path temp) throws Exception {
    CertificadoGrpcPrueba.generarCertificado(temp);
    SSLContext ssl = JwksLocalPrueba.ssl(temp.resolve("prueba.p12"));
    restTls = ssl;
    var server = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.setHttpsConfigurator(new HttpsConfigurator(ssl));
    server.createContext("/v1/academico/periodos/", this::atender);
    server.start();
    rest = server;
  }

  private void atender(HttpExchange intercambio) throws java.io.IOException {
    int status;
    String body;
    String header = intercambio.getRequestHeaders().getFirst("Authorization");
    try {
      if (!"GET".equals(intercambio.getRequestMethod())
          || header == null || !header.startsWith("Bearer ")) {
        responder(intercambio, 401, "Unauthorized");
        return;
      }
      String token = header.substring(7);
      var jwt = java.util.Objects.requireNonNull(peoDecoder).decode(token);
      UUID.fromString(jwt.getClaimAsString("tid"));
      String path = intercambio.getRequestURI().getPath();
      UUID id = UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
      var port = new AcademiaGrpcAdapter(cliente("Bearer " + token), 5000);
      var respuesta = new AcademicoController(port).obtenerPeriodoAcademico(id);
      status = 200;
      body = respuesta.getId().toString();
    } catch (AcademiaException failure) {
      var problem = new ManejadorErroresAcademicos().fallaAcademica(failure);
      status = problem.getStatus();
      body = "Academic request could not be completed";
    } catch (RuntimeException failure) {
      status = 401;
      body = "Unauthorized";
    }
    responder(intercambio, status, body);
  }

  private static void responder(HttpExchange intercambio, int status, String body)
      throws java.io.IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    intercambio.sendResponseHeaders(status, bytes.length);
    try (var salida = intercambio.getResponseBody()) {
      salida.write(bytes);
    }
  }

  @Test
  void autenticaAutorizaYAislaDeRestHastaPostgres() throws Exception {
    var periodo =
        cliente("Bearer " + autorizado)
            .createPeriod(
                CreatePeriodRequest.newBuilder()
                    .setCode("REST")
                    .setName("Periodo")
                    .setStartDate("2027-01-01")
                    .setEndDate("2027-12-31")
                    .build());
    var permitido = solicitar(periodo.getId(), autorizado);
    assertThat(permitido.statusCode()).isEqualTo(200);
    assertThat(permitido.body()).isEqualTo(periodo.getId());
    assertThat(solicitar(periodo.getId(), "invalido").statusCode()).isEqualTo(401);
    assertThat(solicitar(periodo.getId(), expirado).statusCode()).isEqualTo(401);
    var prohibido = solicitar(periodo.getId(), denegado);
    assertThat(prohibido.statusCode()).isEqualTo(403);
    assertThat(prohibido.body()).isEqualTo("Academic request could not be completed");
    assertThat(solicitar(periodo.getId(), tenantDesconocido).statusCode()).isEqualTo(403);
    var aislado = solicitar(periodo.getId(), otroTenant);
    assertThat(aislado.statusCode()).isEqualTo(404);
    assertThat(aislado.body()).isEqualTo("Academic request could not be completed");
  }

  private HttpResponse<String> solicitar(String id, String token) throws Exception {
    var server = java.util.Objects.requireNonNull(rest);
    var cliente = HttpClient.newBuilder().sslContext(java.util.Objects.requireNonNull(restTls)).build();
    var request = HttpRequest.newBuilder()
        .uri(URI.create("https://localhost:" + server.getAddress().getPort() + "/v1/academico/periodos/" + id))
        .header("Authorization", "Bearer " + token)
        .GET().build();
    return cliente.send(request, HttpResponse.BodyHandlers.ofString());
  }

  @AfterEach
  void cerrarRestYJwks() {
    if (rest != null) {
      rest.stop(0);
    }
    if (jwks != null) {
      jwks.close();
    }
  }
}
