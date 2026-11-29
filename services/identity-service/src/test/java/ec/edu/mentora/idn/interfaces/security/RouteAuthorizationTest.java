package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Who can call each route, with tokens that are valid. */
@ConfiguredApiTest
class RouteAuthorizationTest {
  @Autowired private TestApi api;

  private final UUID institution = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void anAdministratorReachesTheRouteInTheInstitutionOfTheToken() {
    TestApi.Reply reply = createAccount();

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).isEqualTo(institution.toString());
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void theInstitutionNeverComesFromTheClient() {
    String other = UUID.randomUUID().toString();

    TestApi.Reply reply =
        api.call(
            "POST",
            "/v1/accounts?tid=" + other + "&tenantId=" + other,
            TestAuthority.token(claims),
            Map.of("X-Tenant-Id", other));

    assertThat(reply.body()).isEqualTo(institution.toString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"AUT", "SEC", "DOC", "EST", "REP", "PLT_ADMIN", "adm", "ROLE_ADM"})
  void otherRolesAreForbidden(String role) {
    claims.put("roles", List.of(role));

    assertThat(createAccount().status()).isEqualTo(403);
  }

  @Test
  void rolesMustBeAListThatNamesTheAdministrator() {
    claims.put("roles", "ADM");
    assertThat(createAccount().status()).isEqualTo(403);

    claims.remove("roles");
    assertThat(createAccount().status()).isEqualTo(403);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "institution", "1-1-1-1-1"})
  void anAdministratorWithoutAValidInstitutionIsForbidden(String tid) {
    claims.put("tid", tid);

    assertThat(createAccount().status()).isEqualTo(403);
  }

  @Test
  void theInstitutionMustBeExactlyOne() {
    claims.put("tid", List.of(institution.toString()));
    assertThat(createAccount().status()).isEqualTo(403);

    claims.remove("tid");
    assertThat(createAccount().status()).isEqualTo(403);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/without-rule", "/v1/accounts", "/actuator/env"})
  void routesWithoutARuleAreDeniedEvenToAnAdministrator(String path) {
    assertThat(api.call("GET", path, TestAuthority.token(claims)).status()).isEqualTo(403);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/without-rule", "/v1/accounts", "/actuator/env"})
  void routesWithoutARuleAskForCredentials(String path) {
    assertThat(api.call("GET", path, "").status()).isEqualTo(401);
  }

  @Test
  void healthStaysOpen() {
    assertThat(api.call("GET", "/actuator/health", "").status()).isEqualTo(200);
  }

  private TestApi.Reply createAccount() {
    return api.call("POST", "/v1/accounts", TestAuthority.token(claims));
  }
}
