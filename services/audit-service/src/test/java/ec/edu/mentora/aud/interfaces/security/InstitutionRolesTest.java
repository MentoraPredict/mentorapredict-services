package ec.edu.mentora.aud.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** A token grants its roles only inside the institution its tid claim names. */
class InstitutionRolesTest {
  private final InstitutionRoles roles = new InstitutionRoles();
  private final UUID tenant = UUID.randomUUID();

  @Test
  void theRolesOfATokenWithAnInstitutionBecomeAuthorities() {
    Jwt token = token(tenant.toString(), List.of("ADM", "CUSTOM:" + UUID.randomUUID()));

    assertThat(roles.convert(token))
        .extracting(GrantedAuthority::getAuthority)
        .contains("ROLE_ADM")
        .hasSize(2);
  }

  @Test
  void platformRolesGrantNothingHere() {
    Jwt token = token(tenant.toString(), List.of("PLT_ADMIN", "PLT_SUPPORT"));

    assertThat(roles.convert(token)).isEmpty();
  }

  @Test
  void withoutAValidInstitutionNothingIsGranted() {
    assertThat(roles.convert(token(null, List.of("ADM")))).isEmpty();
    assertThat(roles.convert(token("not-a-uuid", List.of("ADM")))).isEmpty();
    assertThat(roles.convert(token(tenant.toString().toUpperCase(Locale.ROOT), List.of("ADM"))))
        .isEmpty();
  }

  @Test
  void rolesThatAreNotTextAreIgnored() {
    Jwt token = token(tenant.toString(), List.of(1, "ADM"));

    assertThat(roles.convert(token))
        .extracting(GrantedAuthority::getAuthority)
        .containsExactly("ROLE_ADM");
  }

  @Test
  void theUserIsTheSubjectWhenItIsAUuid() {
    UUID user = UUID.randomUUID();

    assertThat(InstitutionRoles.user(subject(user.toString()))).contains(user);
    assertThat(InstitutionRoles.user(subject("someone"))).isEmpty();
  }

  private static Jwt token(@Nullable String tid, List<?> roles) {
    Jwt.Builder builder = Jwt.withTokenValue("t").header("alg", "none").claim("roles", roles);
    if (tid != null) {
      builder.claim("tid", tid);
    }
    return builder.build();
  }

  private static Jwt subject(String subject) {
    return Jwt.withTokenValue("t").header("alg", "none").subject(subject).build();
  }
}
