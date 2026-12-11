package ec.edu.mentora.tenant.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.ReadInstitutionIdUseCase;
import ec.edu.mentora.tenant.interfaces.security.SecurityConfiguration.InstitutionRoles;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class InstitutionRolesTest {
  private final UUID institution = UUID.randomUUID();
  private final InstitutionRoles roles = new InstitutionRoles(() -> institution);

  private static Jwt token(Object tid, List<String> roles) {
    return Jwt.withTokenValue("token")
        .header("alg", "RS256")
        .subject("subject")
        .claim("tid", tid)
        .claim("roles", roles)
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .build();
  }

  private static List<String> names(Iterable<? extends GrantedAuthority> authorities) {
    return java.util.stream.StreamSupport.stream(authorities.spliterator(), false)
        .map(GrantedAuthority::getAuthority)
        .toList();
  }

  @Test
  void grantsTheRolesOfATokenOfThisInstitution() {
    assertThat(names(roles.convert(token(institution.toString(), List.of("ADM", "TCH")))))
        .containsExactlyInAnyOrder(InstitutionRoles.MEMBER, "ROLE_ADM", "ROLE_TCH");
  }

  @Test
  void aTokenOfThisInstitutionWithoutRolesIsStillAMember() {
    assertThat(names(roles.convert(token(institution.toString(), List.of()))))
        .containsExactly(InstitutionRoles.MEMBER);
  }

  @Test
  void grantsNothingToATokenOfAnotherInstitutionOrWithoutOne() {
    assertThat(roles.convert(token(UUID.randomUUID().toString(), List.of("ADM")))).isEmpty();
    assertThat(roles.convert(token("not-an-id", List.of("ADM")))).isEmpty();
    assertThat(
            roles.convert(token(institution.toString().toUpperCase(Locale.ROOT), List.of("ADM"))))
        .isEmpty();
  }

  @Test
  void platformRolesGrantNothing() {
    assertThat(names(roles.convert(token(institution.toString(), List.of("PLT_OPS", "ADM")))))
        .containsExactlyInAnyOrder(InstitutionRoles.MEMBER, "ROLE_ADM");
  }

  @Test
  void grantsNothingWhileTheInstitutionIsNotInstalled() {
    ReadInstitutionIdUseCase notInstalled =
        () -> {
          throw new ServiceUnavailableException("not installed");
        };

    assertThat(
            new InstitutionRoles(notInstalled)
                .convert(token(institution.toString(), List.of("ADM"))))
        .isEmpty();
  }
}
