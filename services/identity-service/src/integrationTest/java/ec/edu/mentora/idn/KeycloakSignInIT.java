package ec.edu.mentora.idn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ec.edu.mentora.idn.application.port.in.account.CreateAccountUseCase;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakTestRealm;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

/** Acceptance of the sign-in with Keycloak: from the account to a token of identity-service. */
// The scenario crosses the account, Keycloak, the routes and the revocation.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@LocalSignInTest
class KeycloakSignInIT {
  private static final String APPLICATION = "https://app.example.test/auth/callback";
  private static final String PASSWORD = "test-only-password";

  /** The example verifier and challenge of RFC 7636. */
  private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";

  private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

  private final KeycloakLoginPage browser = new KeycloakLoginPage();

  @Autowired private SessionHttp http;
  @Autowired private LocalPeople people;
  @Autowired private CreateAccountUseCase accounts;
  @Autowired private RevokeUserSessionsUseCase revocation;
  @Autowired private TenantDatabase database;
  @Autowired private JdbcTemplate jdbc;

  @DynamicPropertySource
  static void keycloak(DynamicPropertyRegistry settings) {
    KeycloakTestRealm realm = KeycloakTestRealm.shared();
    settings.add("mentora.keycloak.base-url", realm::address);
    settings.add("mentora.keycloak.client-secret", realm::serviceSecret);
    settings.add(
        "mentora.sign-in.callback-url",
        () -> "http://localhost:8081/v1/redirect-sign-ins/callback");
    settings.add("mentora.sign-in.return-urls", () -> APPLICATION);
  }

  @Test
  void somebodyWithAnAccountGetsATokenOfIdentityServiceAndLosesItWhenRevoked() {
    UUID account = newKeycloakAccount();

    String code = parameter(signInOnKeycloak(username(account)), "code");
    MockHttpServletResponse session = exchange(code, VERIFIER);

    assertThat(session.getStatus()).isEqualTo(200);
    assertThat(SessionHttp.claims(SessionHttp.field(session, "accessToken")))
        .contains("\"idp\":\"keycloak\"", "\"sub\":\"" + account + "\"");
    assertThat(KeycloakTestRealm.shared().openSessions(account)).isZero();
    assertThat(exchange(code, VERIFIER).getStatus()).isEqualTo(401);

    MockHttpServletResponse renewed = http.renew(SessionHttp.field(session, "refreshToken"));
    assertThat(renewed.getStatus()).isEqualTo(200);

    people.asInstitution(() -> revocation.execute(people.institution(), account));
    assertThat(http.renew(SessionHttp.field(renewed, "refreshToken")).getStatus()).isEqualTo(401);
  }

  @Test
  void afterSigningOutTheSameBrowserIsAskedForThePasswordAgain() {
    UUID account = newKeycloakAccount();
    MockHttpServletResponse session =
        exchange(parameter(signInOnKeycloak(username(account)), "code"), VERIFIER);
    String refreshToken = SessionHttp.field(session, "refreshToken");

    http.send(SessionHttp.post("/v1/sessions/closure", Map.of("refreshToken", refreshToken)));

    assertThat(http.renew(refreshToken).getStatus()).isEqualTo(401);
    assertThat(browser.asksForPassword(location(begin(APPLICATION)))).isTrue();
  }

  @Test
  void aCodeIsUselessWithoutTheVerifierOfWhoStarted() {
    UUID account = newKeycloakAccount();
    String code = parameter(signInOnKeycloak(username(account)), "code");

    assertThat(exchange(code, VERIFIER.replace('d', 'e')).getStatus()).isEqualTo(401);
    assertThat(exchange(code, VERIFIER).getStatus()).isEqualTo(401);
  }

  @Test
  void beingKnownByKeycloakIsNotEnough() {
    String stranger = KeycloakTestRealm.shared().strangerOf(people.institution());

    URI back = signInOnKeycloak(stranger);

    assertThat(parameter(back, "error")).isEqualTo("access_denied");
  }

  @Test
  void onlyTheListedApplicationsAreReturnedTo() {
    assertThat(begin("https://evil.example.test/callback").getStatus()).isEqualTo(400);
  }

  /** Created the way an administrator does it, then activated as its owner would. */
  private UUID newKeycloakAccount() {
    UUID person = UUID.randomUUID();
    String email = person + "@example.test";
    database.asTenant(
        people.institution(),
        () ->
            jdbc.update(
                "insert into idn.known_people values (?, ?, 1, true)",
                people.institution(),
                person));
    UUID account =
        Objects.requireNonNull(
            people
                .asInstitution(() -> accounts.execute(people.institution(), person, email))
                .accountId());
    KeycloakTestRealm.shared().activate(account, people.institution(), email, PASSWORD);
    return account;
  }

  private String username(UUID account) {
    String person =
        people.read("select person_id::text from idn.institution_users where user_id = ?", account);
    return "mp-" + people.institution() + "-" + person;
  }

  private MockHttpServletResponse begin(String application) {
    return http.send(
        get("/v1/redirect-sign-ins")
            .param("methodId", AccessProviders.ownAccountsId(people.institution()).toString())
            .param("client", "MOBILE")
            .param("returnUri", application)
            .param("codeChallenge", CHALLENGE));
  }

  /** The whole way in the browser: to Keycloak, back to the service and on to the application. */
  private URI signInOnKeycloak(String username) {
    MockHttpServletResponse start = begin(APPLICATION);
    assertThat(start.getStatus()).isEqualTo(302);
    URI callback = browser.signIn(location(start), username, PASSWORD);
    MultiValueMap<String, String> answer =
        UriComponentsBuilder.fromUri(callback).build().getQueryParams();
    MockHttpServletResponse back =
        http.send(
            get("/v1/redirect-sign-ins/callback")
                .param("state", Objects.requireNonNull(answer.getFirst("state")))
                .param("code", Objects.requireNonNull(answer.getFirst("code"))));
    assertThat(back.getStatus()).isEqualTo(302);
    assertThat(location(back)).startsWith(APPLICATION + "?");
    return URI.create(location(back));
  }

  private static String location(MockHttpServletResponse response) {
    return Objects.requireNonNull(response.getHeader("Location"));
  }

  private MockHttpServletResponse exchange(String code, String verifier) {
    return http.send(
        SessionHttp.post(
            "/v1/redirect-sign-ins/sessions",
            Map.of("client", "MOBILE", "code", code, "codeVerifier", verifier)));
  }

  private static String parameter(URI address, String name) {
    return Objects.requireNonNull(
        UriComponentsBuilder.fromUri(address).build().getQueryParams().getFirst(name));
  }
}
