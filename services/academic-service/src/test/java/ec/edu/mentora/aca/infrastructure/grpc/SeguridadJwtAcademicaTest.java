package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.grpc.Metadata;
import io.grpc.Status;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class SeguridadJwtAcademicaTest {
  private static final String METODO = "mentora.academic.v1.AcademicService/GetPeriod";

  @Test
  void identidadVerificadaYPoliticaDeterminanTenant() {
    UUID tenant = UUID.randomUUID();
    JwtDecoder decoder = mock(JwtDecoder.class);
    when(decoder.decode("valido")).thenReturn(jwt(tenant));
    var seguridad =
        new SeguridadJwtAcademica(
            decoder,
            (metodo, sujeto, tid, roles) ->
                metodo.equals(METODO) && roles.contains("AUTORIZADO") && tid.equals(tenant));
    assertThat(seguridad.autenticarYAutorizar(METODO, credenciales("valido"))).isEqualTo(tenant);
    assertThatThrownBy(() -> seguridad.autenticarYAutorizar("otro", credenciales("valido")))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.PERMISSION_DENIED));
    var rechazar = new SeguridadJwtAcademica(decoder, (metodo, sujeto, tid, roles) -> false);
    assertThatThrownBy(() -> rechazar.autenticarYAutorizar(METODO, credenciales("valido")))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.PERMISSION_DENIED));
  }

  @Test
  void rechazaTokenSinVerificacionYCredencialesAusentes() {
    JwtDecoder decoder = mock(JwtDecoder.class);
    when(decoder.decode("invalido")).thenThrow(new JwtException("invalid"));
    var seguridad = new SeguridadJwtAcademica(decoder, (metodo, sujeto, tid, roles) -> true);
    assertThatThrownBy(() -> seguridad.autenticarYAutorizar(METODO, credenciales("invalido")))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
    assertThatThrownBy(() -> seguridad.autenticarYAutorizar(METODO, new Metadata()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
  }

  @Test
  void rechazaTenantInvalidoAntesDeConsultarLaPolitica() {
    JwtDecoder decoder = mock(JwtDecoder.class);
    when(decoder.decode("invalido")).thenReturn(jwt("no-es-un-uuid"));
    PoliticaAutorizacionAcademica politica = mock(PoliticaAutorizacionAcademica.class);
    var seguridad = new SeguridadJwtAcademica(decoder, politica);
    assertThatThrownBy(() -> seguridad.autenticarYAutorizar(METODO, credenciales("invalido")))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
    verifyNoInteractions(politica);
  }

  private static Metadata credenciales(String token) {
    Metadata metadata = new Metadata();
    metadata.put(
        Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + token);
    return metadata;
  }

  private static Jwt jwt(UUID tenant) {
    return jwt(tenant.toString());
  }

  private static Jwt jwt(String tenant) {
    return Jwt.withTokenValue("token")
        .header("alg", "RS256")
        .subject("sujeto")
        .claim("tid", tenant)
        .claim("roles", List.of("AUTORIZADO"))
        .claim("jti", "jti")
        .claim("sid", "sid")
        .claim("azp", "azp")
        .claim("idp", "idp")
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .build();
  }
}
