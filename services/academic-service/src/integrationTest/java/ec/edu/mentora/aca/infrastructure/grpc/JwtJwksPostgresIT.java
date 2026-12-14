package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import io.grpc.Status;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("aca-jwks-https-default-factory")
class JwtJwksPostgresIT extends BaseGrpcPostgresIT {
  private static final String ISSUER = "https://issuer.example.test";
  private static final String AUDIENCIA = "aca-test";
  private @Nullable JwksLocalPrueba jwks;
  private @Nullable KeyPair firma;
  private @Nullable KeyPair firmaIncorrecta;
  private String tokenA = "";
  private String tokenB = "";
  private @Nullable UUID tenantA;

  @Override
  InterceptorAcademicoGrpc seguridad(UUID a, UUID b, Path temp) throws Exception {
    KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
    generador.initialize(2048);
    KeyPair clave = generador.generateKeyPair();
    firma = clave;
    firmaIncorrecta = generador.generateKeyPair();
    tenantA = a;
    JwksLocalPrueba local =
        JwksLocalPrueba.iniciar(temp.resolve("jwks"), (RSAPublicKey) clave.getPublic());
    jwks = local;
    var decoder =
        new ConfiguracionSeguridadAcademica().decoderAcademico(ISSUER, local.url(), AUDIENCIA);
    var seguridad = new SeguridadJwtAcademica(decoder, (metodo, sujeto, tenant, roles) -> true);
    tokenA = token(clave, a, AUDIENCIA, Instant.now().plusSeconds(600).getEpochSecond());
    tokenB = token(clave, b, AUDIENCIA, Instant.now().plusSeconds(600).getEpochSecond());
    return new InterceptorAcademicoGrpc(seguridad);
  }

  @AfterEach
  void cerrarJwks() {
    if (jwks != null) {
      jwks.close();
    }
  }

  @Test
  void negocioConJwtTlsPostgresYFirmasInvalidas() throws Exception {
    var a = cliente("Bearer " + tokenA);
    var b = cliente("Bearer " + tokenB);
    var creado =
        a.createPeriod(
            CreatePeriodRequest.newBuilder()
                .setCode("JWKS")
                .setName("Periodo")
                .setStartDate("2027-01-01")
                .setEndDate("2027-12-31")
                .build());
    var solicitud = IdRequest.newBuilder().setId(creado.getId()).build();
    assertThat(a.getPeriod(solicitud).getId()).isEqualTo(creado.getId());
    assertThatThrownBy(() -> b.getPeriod(solicitud))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode()).isEqualTo(Status.Code.NOT_FOUND));
    UUID tenant = java.util.Objects.requireNonNull(tenantA);
    KeyPair correcta = java.util.Objects.requireNonNull(firma);
    KeyPair incorrecta = java.util.Objects.requireNonNull(firmaIncorrecta);
    rechazar(
        token(incorrecta, tenant, AUDIENCIA, Instant.now().plusSeconds(600).getEpochSecond()),
        solicitud);
    rechazar(
        token(correcta, tenant, AUDIENCIA, Instant.now().minusSeconds(600).getEpochSecond()),
        solicitud);
    rechazar(
        token(correcta, tenant, "otra", Instant.now().plusSeconds(600).getEpochSecond()),
        solicitud);
    rechazar("", solicitud);
    rechazar("no-es-un-jwt", solicitud);
  }

  @Test
  void tlsRechazaCertificadoNoConfiable() throws Exception {
    var canalNoConfiable = NettyChannelBuilder.forAddress("localhost", puertoServidor()).build();
    try {
      var stub =
          ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc.newBlockingStub(canalNoConfiable)
              .withDeadlineAfter(5, TimeUnit.SECONDS);
      assertThatThrownBy(
              () ->
                  stub.getPeriod(
                      IdRequest.newBuilder().setId(UUID.randomUUID().toString()).build()))
          .satisfies(
              error ->
                  assertThat(Status.fromThrowable(error).getCode())
                      .isIn(Status.Code.UNAVAILABLE, Status.Code.DEADLINE_EXCEEDED));
    } finally {
      canalNoConfiable.shutdownNow();
      assertThat(canalNoConfiable.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  private void rechazar(String token, IdRequest solicitud) {
    assertThatThrownBy(() -> cliente("Bearer " + token).getPeriod(solicitud))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
  }

  static String token(KeyPair clave, UUID tenant, String aud, long exp) throws Exception {
    return tokenConDatos(clave, tenant, new DatosToken(aud, "TEST", exp));
  }

  static String tokenConRol(KeyPair clave, UUID tenant, String rol) throws Exception {
    return tokenConDatos(
        clave,
        tenant,
        new DatosToken(AUDIENCIA, rol, Instant.now().plusSeconds(600).getEpochSecond()));
  }

  private record DatosToken(String audiencia, String rol, long expiracion) {}

  private static String tokenConDatos(KeyPair clave, UUID tenant, DatosToken datos)
      throws Exception {
    long iat = Instant.now().minusSeconds(5).getEpochSecond();
    String claims =
        "{\"iss\":\""
            + ISSUER
            + "\",\"aud\":[\""
            + datos.audiencia()
            + "\"],\"sub\":\"actor\",\"tid\":\""
            + tenant
            + "\",\"roles\":[\""
            + datos.rol()
            + "\"],\"jti\":\"j\",\"sid\":\"s\",\"azp\":\"a\",\"idp\":\"i\",\"iat\":"
            + iat
            + ",\"exp\":"
            + datos.expiracion()
            + "}";
    String entrada =
        codificar("{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"test\"}") + "." + codificar(claims);
    Signature firma = Signature.getInstance("SHA256withRSA");
    firma.initSign(clave.getPrivate());
    firma.update(entrada.getBytes(StandardCharsets.US_ASCII));
    return entrada + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(firma.sign());
  }

  private static String codificar(String texto) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(texto.getBytes(StandardCharsets.UTF_8));
  }
}
