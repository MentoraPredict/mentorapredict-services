package ec.edu.mentora.idn;

import static ec.edu.mentora.idn.SessionHttp.CHOSEN;
import static ec.edu.mentora.idn.SessionHttp.credentials;
import static ec.edu.mentora.idn.SessionHttp.field;
import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Acceptance of the renewal, the closure, the revocation and the change of password. */
@LocalSignInTest
// The scenarios cross the routes of the sessions and the revocation.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class LocalSessionIT {
  private static final String OTHER = "otra clave larga 2027";

  @Autowired private SessionHttp http;
  @Autowired private LocalPeople people;
  @Autowired private RevokeUserSessionsUseCase revocation;

  @Test
  void aRenewalTokenUsedTwiceEndsTheSession() {
    var signed = http.newSignedIn();

    MockHttpServletResponse renewed = http.renew(signed.refreshToken());

    assertThat(renewed.getStatus()).isEqualTo(200);
    assertThat(field(renewed, "refreshToken")).isNotEqualTo(signed.refreshToken());
    assertThat(http.renew(signed.refreshToken()).getStatus()).isEqualTo(401);
    assertThat(http.renew(field(renewed, "refreshToken")).getStatus()).isEqualTo(401);
    assertThat(http.changePassword(field(renewed, "accessToken"), CHOSEN, OTHER).getStatus())
        .isEqualTo(401);
  }

  @Test
  void twoRenewalsAtOnceWithOneTokenDoNotKeepTheSession() {
    var signed = http.newSignedIn();

    var first = CompletableFuture.supplyAsync(() -> http.renew(signed.refreshToken()));
    var second = CompletableFuture.supplyAsync(() -> http.renew(signed.refreshToken()));
    List<MockHttpServletResponse> answers = List.of(first.join(), second.join());

    assertThat(answers).extracting(MockHttpServletResponse::getStatus).containsOnlyOnce(200, 401);
    MockHttpServletResponse winner =
        answers.stream().filter(answer -> answer.getStatus() == 200).findFirst().orElseThrow();
    assertThat(http.renew(field(winner, "refreshToken")).getStatus()).isEqualTo(401);
  }

  @Test
  void theWebKeepsItsTokenInACookieAndSendsAHeaderOfItsOwn() {
    var signed = http.newSignedIn();
    var web = credentials(signed.account().username(), CHOSEN, "WEB", null);
    assertThat(http.signIn(signed.method(), web).getStatus()).isEqualTo(400);

    MockHttpServletResponse opened =
        http.send(
            SessionHttp.post(
                    "/v1/sessions",
                    Map.of(
                        "methodId",
                        signed.method().toString(),
                        "username",
                        signed.account().username(),
                        "password",
                        CHOSEN,
                        "client",
                        "WEB"))
                .header("X-Mentora-CSRF", "1"));

    assertThat(opened.getStatus()).isEqualTo(200);
    assertThat(SessionHttp.text(opened)).doesNotContain("refreshToken\"");
    assertThat(opened.getHeader("Set-Cookie"))
        .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/v1/sessions");
    Cookie cookie = Objects.requireNonNull(opened.getCookie("mentora_refresh"));
    assertThat(http.withCookie("/v1/sessions/renewal", cookie, false).getStatus()).isEqualTo(400);
    MockHttpServletResponse renewed = http.withCookie("/v1/sessions/renewal", cookie, true);
    Cookie next = Objects.requireNonNull(renewed.getCookie("mentora_refresh"));
    MockHttpServletResponse closed = http.withCookie("/v1/sessions/closure", next, true);
    assertThat(closed.getStatus()).isEqualTo(204);
    assertThat(closed.getHeader("Set-Cookie")).contains("Max-Age=0");
    assertThat(http.withCookie("/v1/sessions/renewal", next, true).getStatus()).isEqualTo(401);
  }

  @Test
  void revokingTheSessionsOfAUserEndsTheirs() {
    var signed = http.newSignedIn();

    people.asInstitution(() -> revocation.execute(people.institution(), signed.account().userId()));

    assertThat(http.renew(signed.refreshToken()).getStatus()).isEqualTo(401);
  }

  @Test
  void changingThePasswordAsksForTheSessionAndTheCurrentOne() {
    var signed = http.newSignedIn();
    var web = credentials(signed.account().username(), CHOSEN, "MOBILE", null);
    MockHttpServletResponse other = http.signIn(signed.method(), web);
    String token = signed.accessToken();

    assertThat(http.changePassword("", CHOSEN, OTHER).getStatus()).isEqualTo(401);
    assertThat(http.changePassword(token, "equivocada", OTHER).getStatus()).isEqualTo(403);
    assertThat(http.changePassword(token, CHOSEN, "corta").getStatus()).isEqualTo(422);
    assertThat(http.changePassword(token, CHOSEN, OTHER).getStatus()).isEqualTo(204);

    assertThat(http.renew(field(other, "refreshToken")).getStatus()).isEqualTo(401);
    assertThat(http.renew(signed.refreshToken()).getStatus()).isEqualTo(200);
    assertThat(http.signIn(signed.method(), web).getStatus()).isEqualTo(401);
  }

  @Test
  void onlyTheWebApplicationMayCallFromABrowser() {
    assertThat(preflight("https://app.example.test").getHeader("Access-Control-Allow-Credentials"))
        .isEqualTo("true");
    assertThat(preflight("https://attacker.example.test").getStatus()).isEqualTo(403);
  }

  private MockHttpServletResponse preflight(String origin) {
    return http.send(
        MockMvcRequestBuilders.options("/v1/sessions/renewal")
            .header("Origin", origin)
            .header("Access-Control-Request-Method", "POST")
            .header("Access-Control-Request-Headers", "x-mentora-csrf"));
  }
}
