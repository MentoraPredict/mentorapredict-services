package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakTestRealm;
import ec.edu.mentora.idn.interfaces.security.AccessTokenDecoderConfiguration.ExternalTokenDecoder;
import ec.edu.mentora.idn.interfaces.security.SecurityConfiguration.InstitutionClaim;
import ec.edu.mentora.idn.interfaces.security.SecurityConfiguration.InstitutionRoles;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/** The verifier of the service against tokens signed by a real Keycloak with the realm file. */
class KeycloakAccessTokenIT {
  private static final UUID INSTITUTION = UUID.randomUUID();
  private static JwtDecoder decoder;
  private static KeycloakTestRealm.Tokens tokens;

  @BeforeAll
  static void signInAnAdministrator() {
    KeycloakTestRealm realm = KeycloakTestRealm.shared();
    // No JWKS address: the default one, under the issuer, must work with Keycloak.
    var settings = new AccessTokenSettings(realm.issuer(), "", "mentora-api");
    decoder = ExternalTokenDecoder.of(settings);
    tokens = realm.signIn(INSTITUTION, "ADM");
  }

  @Test
  void aRealAccessTokenGivesTheRoleAndTheInstitution() {
    var token = decoder.decode(tokens.accessToken());

    assertThat(InstitutionClaim.of(token)).contains(INSTITUTION);
    assertThat(new InstitutionRoles(() -> INSTITUTION).convert(token))
        .extracting(Object::toString)
        .containsExactly("INSTITUTION_MEMBER", "ROLE_ADM");
  }

  @Test
  void theSameTokenGrantsNothingInAnInstallationOfAnotherInstitution() {
    var token = decoder.decode(tokens.accessToken());

    assertThat(new InstitutionRoles(UUID::randomUUID).convert(token)).isEmpty();
  }

  @Test
  void theIdTokenOfTheSameSignInIsNotAnAccessToken() {
    assertThatThrownBy(() -> decoder.decode(tokens.idToken())).isInstanceOf(JwtException.class);
  }
}
