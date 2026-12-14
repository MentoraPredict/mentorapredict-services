package ec.edu.mentora.aca.infrastructure.grpc;

import java.net.URI;
import java.util.Base64;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** No identities or permissions are assumed: a reviewed policy must be supplied externally. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "aca.grpc.enabled", havingValue = "true")
class ConfiguracionSeguridadAcademica {
  @Bean
  JwtDecoder decoderAcademicoConfigurado(
      @Value("${aca.grpc.jwt.issuer}") String issuer,
      @Value("${aca.grpc.jwt.jwk-set-uri}") String jwks,
      @Value("${aca.grpc.jwt.audience}") String audience,
      Environment environment) {
    boolean local =
        environment.matchesProfiles("local-synthetic & !prod & !qa")
            && environment.getProperty("aca.grpc.local-policy.enabled", Boolean.class, false);
    return crearDecoder(issuer, jwks, audience, local);
  }

  JwtDecoder decoderAcademico(String issuer, String jwks, String audience) {
    return crearDecoder(issuer, jwks, audience, false);
  }

  private JwtDecoder crearDecoder(String issuer, String jwks, String audience, boolean local) {
    URI issuerUri = URI.create(issuer);
    boolean localIssuer = local && esIssuerLocal(issuerUri);
    if ((!"https".equalsIgnoreCase(issuerUri.getScheme()) && !localIssuer)
        || !"https".equalsIgnoreCase(URI.create(jwks).getScheme())
        || audience.isBlank()) {
      throw new IllegalArgumentException("Secure JWT configuration is required");
    }
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
    var aud =
        new JwtClaimValidator<List<String>>(
            "aud", value -> value != null && value.contains(audience));
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), aud));
    return decoder;
  }

  private static boolean esIssuerLocal(URI issuer) {
    return "http".equalsIgnoreCase(issuer.getScheme())
        && "localhost".equalsIgnoreCase(issuer.getHost())
        && issuer.getPort() > 0
        && (issuer.getPath() == null || issuer.getPath().isEmpty())
        && issuer.getQuery() == null
        && issuer.getFragment() == null
        && issuer.getUserInfo() == null;
  }

  @Bean
  SeguridadAcademicaGrpc seguridadAcademicaGrpc(
      JwtDecoder decoder, PoliticaAutorizacionAcademica politica) {
    return new SeguridadJwtAcademica(decoder, politica);
  }

  @Bean
  CursoresAcademicosGrpc cursoresAcademicosGrpc(
      @Value("${aca.grpc.cursor.hmac-key-base64}") String clave) {
    return new CursoresHmacAcademicos(Base64.getDecoder().decode(clave));
  }
}
