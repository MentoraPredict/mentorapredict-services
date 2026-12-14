package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.grpc.Metadata;
import io.grpc.Status;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class JwtCriptograficoTest {
  private static final String ISSUER = "https://identity.example.test";
  private static final String AUDIENCIA = "aca-test";
  private static final String METODO = "mentora.academic.v1.AcademicService/GetPeriod";

  @Test
  void aceptaClaimsComoIdentityConAudienciaConfigurada() throws Exception {
    KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
    generador.initialize(2048);
    KeyPair clave = generador.generateKeyPair();
    UUID tenant = UUID.randomUUID();
    var decoder = decoder(clave, "mentora-api");
    var seguridad =
        new SeguridadJwtAcademica(
            decoder,
            (metodo, sujeto, tid, roles) ->
                metodo.equals(METODO)
                    && sujeto.equals("018f0000-0000-7000-8000-000000000002")
                    && tid.equals(tenant)
                    && roles.equals(java.util.Set.of("ADM")));
    long exp = Instant.now().plusSeconds(295).getEpochSecond();
    String token = token(clave, tenant, new Datos(ISSUER, "mentora-api", exp));
    assertThat(seguridad.autenticarYAutorizar(METODO, metadata(token))).isEqualTo(tenant);
    rechazar(seguridad(clave), token);
  }

  @Test
  void compruebaFirmaIssuerAudienceYExpiracion() throws Exception {
    KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
    generador.initialize(2048);
    KeyPair clave = generador.generateKeyPair();
    KeyPair otraClave = generador.generateKeyPair();
    UUID tenant = UUID.randomUUID();
    var seguridad = seguridad(clave);
    long futuro = Instant.now().plusSeconds(600).getEpochSecond();
    assertThat(
            seguridad.autenticarYAutorizar(
                METODO, metadata(token(clave, tenant, new Datos(ISSUER, AUDIENCIA, futuro)))))
        .isEqualTo(tenant);
    Metadata identidadFalsificada =
        metadata(token(clave, tenant, new Datos(ISSUER, AUDIENCIA, futuro)));
    identidadFalsificada.put(
        Metadata.Key.of("x-tenant-id", Metadata.ASCII_STRING_MARSHALLER),
        UUID.randomUUID().toString());
    assertThat(seguridad.autenticarYAutorizar(METODO, identidadFalsificada)).isEqualTo(tenant);
    rechazar(seguridad, token(otraClave, tenant, new Datos(ISSUER, AUDIENCIA, futuro)));
    rechazar(
        seguridad, token(clave, tenant, new Datos("https://otro.example.test", AUDIENCIA, futuro)));
    rechazar(seguridad, token(clave, tenant, new Datos(ISSUER, "otro", futuro)));
    rechazar(
        seguridad,
        token(
            clave,
            tenant,
            new Datos(ISSUER, AUDIENCIA, Instant.now().minusSeconds(600).getEpochSecond())));
    rechazar(seguridad, token(clave, tenant, new Datos(ISSUER, AUDIENCIA, 0)));
  }

  private static SeguridadJwtAcademica seguridad(KeyPair clave) {
    return new SeguridadJwtAcademica(
        decoder(clave, AUDIENCIA), (metodo, sujeto, tenant, roles) -> true);
  }

  private static NimbusJwtDecoder decoder(KeyPair clave, String audiencia) {
    var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) clave.getPublic()).build();
    var aud = new JwtClaimValidator<List<String>>("aud", x -> x != null && x.contains(audiencia));
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER), aud));
    return decoder;
  }

  private static void rechazar(SeguridadJwtAcademica seguridad, String token) {
    assertThatThrownBy(() -> seguridad.autenticarYAutorizar(METODO, metadata(token)))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
  }

  private static Metadata metadata(String token) {
    Metadata metadata = new Metadata();
    metadata.put(
        Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + token);
    return metadata;
  }

  private record Datos(String issuer, String audience, long exp) {}

  private static String token(KeyPair clave, UUID tenant, Datos datos) throws Exception {
    long iat = Instant.now().minusSeconds(5).getEpochSecond();
    String claims =
        "{\"iss\":\""
            + datos.issuer()
            + "\",\"aud\":[\""
            + datos.audience()
            + "\"],\"sub\":\"018f0000-0000-7000-8000-000000000002\",\"tid\":\""
            + tenant
            + "\",\"roles\":[\"ADM\"],\"jti\":\"j\",\"sid\":\"s\","
            + "\"azp\":\"mentora-web\",\"idp\":\"propio\",\"amr\":[\"pwd\"],\"iat\":"
            + iat
            + (datos.exp() == 0 ? "" : ",\"exp\":" + datos.exp())
            + "}";
    String entrada = codificar("{\"alg\":\"RS256\",\"typ\":\"JWT\"}") + "." + codificar(claims);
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
