package ec.edu.mentora.idn;

import static ec.edu.mentora.idn.SessionHttp.CHOSEN;
import static ec.edu.mentora.idn.SessionHttp.credentials;
import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;

/** Acceptance of the sign-in with user name and password, from the account to its token. */
// The acceptance scenarios cross the account, its roles, the routes and the logs.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@LocalSignInTest
@ExtendWith(OutputCaptureExtension.class)
class LocalSignInIT {
  @Autowired private SessionHttp http;
  @Autowired private LocalPeople people;
  @Autowired private UserRoleStorePort roles;

  @Test
  void aTemporaryPasswordMustBeReplacedByAnAcceptableOne() {
    UUID method = people.localMethod(true);
    var account = people.newAccount();

    assertThat(status(method, account, account.temporaryPassword(), null)).isEqualTo(403);
    assertThat(status(method, account, account.temporaryPassword(), "corta")).isEqualTo(422);
    assertThat(status(method, account, account.temporaryPassword(), "Password123")).isEqualTo(422);
    assertThat(status(method, account, account.temporaryPassword(), CHOSEN)).isEqualTo(200);
    assertThat(status(method, account, account.temporaryPassword(), null)).isEqualTo(401);
    assertThat(status(method, account, CHOSEN, null)).isEqualTo(200);
  }

  @Test
  void theAccessTokenCarriesTheClaimsOfTheContract() {
    var signed = http.newSignedIn();

    assertThat(SessionHttp.claims(signed.accessToken()))
        .contains(
            "\"sub\":\"" + signed.account().userId() + "\"",
            "\"tid\":\"" + people.institution() + "\"",
            "\"idp\":\"propio\"",
            "\"amr\":[\"pwd\"]",
            "\"azp\":\"mentora-mobile\"",
            "\"sid\":",
            "\"jti\":",
            "\"roles\":");
  }

  @Test
  void aWrongPasswordAMissingUserAndALockedAccountAnswerTheSame() {
    var signed = http.newSignedIn();
    String username = signed.account().username();

    MockHttpServletResponse missing = attempt(signed.method(), "nadie", CHOSEN);
    List<MockHttpServletResponse> failures =
        IntStream.range(0, 5)
            .mapToObj(index -> attempt(signed.method(), username, "equivocada"))
            .toList();
    MockHttpServletResponse locked = attempt(signed.method(), username, CHOSEN);

    assertThat(locked.getStatus()).isEqualTo(401);
    assertThat(failures)
        .allSatisfy(
            failure -> {
              assertThat(failure.getStatus()).isEqualTo(missing.getStatus()).isEqualTo(401);
              assertThat(SessionHttp.text(failure))
                  .isEqualTo(SessionHttp.text(missing))
                  .isEqualTo(SessionHttp.text(locked));
            });
  }

  @Test
  void aMethodThatIsNotOfferedSignsNobodyIn() {
    var signed = http.newSignedIn();
    people.localMethod(false);
    try {
      assertThat(attempt(signed.method(), signed.account().username(), CHOSEN).getStatus())
          .isEqualTo(401);
      assertThat(http.renew(signed.refreshToken()).getStatus()).isEqualTo(401);
    } finally {
      people.localMethod(true);
    }
  }

  @Test
  void anAdministratorCannotSignInWithAPasswordAlone() {
    var signed = http.newSignedIn();
    people.asInstitution(
        () -> {
          roles.give(people.institution(), signed.account().userId(), "ADM");
          return true;
        });

    assertThat(attempt(signed.method(), signed.account().username(), CHOSEN).getStatus())
        .isEqualTo(401);
    assertThat(http.renew(signed.refreshToken()).getStatus()).isEqualTo(401);
  }

  @Test
  void onlyHashesAreStoredAndNoLogCarriesAPassword(CapturedOutput output) {
    var signed = http.newSignedIn();
    attempt(signed.method(), signed.account().username(), "otra clave equivocada");
    UUID user = signed.account().userId();

    assertThat(people.read("select password_hash from idn.local_accounts where user_id = ?", user))
        .startsWith("$argon2id$")
        .doesNotContain(CHOSEN);
    assertThat(
            people.read(
                "select string_agg(row_to_json(r)::text, '') from idn.local_sign_ins r"
                    + " where username = ?",
                signed.account().username()))
        .contains("ACCEPTED", "REFUSED")
        .doesNotContain(CHOSEN, "equivocada", signed.account().temporaryPassword());
    assertThat(output.getAll())
        .doesNotContain(
            CHOSEN,
            "otra clave equivocada",
            signed.account().temporaryPassword(),
            signed.refreshToken());
  }

  private int status(
      UUID method,
      CreateLocalAccountResult.Issued account,
      String password,
      @Nullable String chosen) {
    return http.signIn(method, credentials(account.username(), password, "MOBILE", chosen))
        .getStatus();
  }

  private MockHttpServletResponse attempt(UUID method, String username, String password) {
    return http.signIn(method, credentials(username, password, "MOBILE", null));
  }
}
