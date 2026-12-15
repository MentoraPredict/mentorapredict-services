package ec.edu.mentora.aca.infrastructure.grpc;

import io.grpc.Metadata;
import io.grpc.Status;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Extracts the tenant exclusively from a validated JWT. */
final class SeguridadJwtAcademica implements SeguridadAcademicaGrpc {
  private static final Metadata.Key<String> AUTORIZACION =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
  private static final Set<String> METODOS =
      Set.of(
          "mentora.academic.v1.AcademicService/CreatePeriod",
          "mentora.academic.v1.AcademicService/GetPeriod",
          "mentora.academic.v1.AcademicService/ListPeriods",
          "mentora.academic.v1.AcademicService/UpdatePeriod",
          "mentora.academic.v1.AcademicService/ActivatePeriod",
          "mentora.academic.v1.AcademicService/ClosePeriod",
          "mentora.academic.v1.AcademicService/CancelPeriod",
          "mentora.academic.v1.AcademicService/CreateLevel",
          "mentora.academic.v1.AcademicService/ListLevels",
          "mentora.academic.v1.AcademicService/UpdateLevel",
          "mentora.academic.v1.AcademicService/CreateCourse",
          "mentora.academic.v1.AcademicService/GetCourse",
          "mentora.academic.v1.AcademicService/ListCourses",
          "mentora.academic.v1.AcademicService/UpdateCourse",
          "mentora.academic.v1.AcademicService/CreateGroup",
          "mentora.academic.v1.AcademicService/GetGroup",
          "mentora.academic.v1.AcademicService/ListGroups",
          "mentora.academic.v1.AcademicService/OpenGroup",
          "mentora.academic.v1.AcademicService/CloseGroup",
          "mentora.academic.v1.AcademicService/UpdateCapacity",
          "mentora.academic.v1.AcademicService/GetAcademicStructure",
          "grpc.health.v1.Health/Check",
          "grpc.health.v1.Health/Watch");
  private final JwtDecoder decoder;
  private final PoliticaAutorizacionAcademica politica;

  SeguridadJwtAcademica(JwtDecoder decoder, PoliticaAutorizacionAcademica politica) {
    this.decoder = decoder;
    this.politica = politica;
  }

  @Override
  public UUID autenticarYAutorizar(String metodo, Metadata metadatos) {
    String cabecera = metadatos.get(AUTORIZACION);
    if (cabecera == null || !cabecera.startsWith("Bearer ")) {
      throw Status.UNAUTHENTICATED.asRuntimeException();
    }
    Jwt jwt;
    UUID tenant;
    Set<String> roles;
    String sujeto;
    try {
      String token = cabecera.substring(7).trim();
      if (token.isEmpty()) {
        throw new IllegalArgumentException();
      }
      jwt = decoder.decode(token);
      validarClaims(jwt);
      sujeto = java.util.Objects.requireNonNull(jwt.getSubject());
      tenant = UUID.fromString(jwt.getClaimAsString("tid"));
      List<String> valores = jwt.getClaimAsStringList("roles");
      if (valores == null || valores.isEmpty() || valores.stream().anyMatch(String::isBlank)) {
        throw new IllegalArgumentException();
      }
      roles = Set.copyOf(valores);
    } catch (RuntimeException error) {
      throw Status.UNAUTHENTICATED.asRuntimeException();
    }
    if (!METODOS.contains(metodo) || !politica.permite(metodo, sujeto, tenant, roles)) {
      throw Status.PERMISSION_DENIED.asRuntimeException();
    }
    return tenant;
  }

  private static void validarClaims(Jwt jwt) {
    if (List.of("jti", "sub", "sid", "roles", "azp", "idp", "tid", "iat", "exp").stream()
        .anyMatch(claim -> jwt.getClaims().get(claim) == null)) {
      throw new IllegalArgumentException();
    }
    String sujeto = jwt.getSubject();
    if (sujeto == null || sujeto.isBlank() || jwt.getExpiresAt() == null) {
      throw new IllegalArgumentException();
    }
  }
}
