package ec.edu.mentora.aca.infrastructure.grpc;

import java.net.URI;
import java.util.Base64;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
  JwtDecoder decoderAcademico(
      @Value("${aca.grpc.jwt.issuer}") String issuer,
      @Value("${aca.grpc.jwt.jwk-set-uri}") String jwks,
      @Value("${aca.grpc.jwt.audience}") String audience) {
    if (!"https".equalsIgnoreCase(URI.create(issuer).getScheme())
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
