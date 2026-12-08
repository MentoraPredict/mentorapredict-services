package ec.edu.mentora.idn;

import static ec.edu.mentora.idn.SessionHttp.CHOSEN;
import static ec.edu.mentora.idn.SessionHttp.credentials;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

/** Acceptance: a new installation has an administrator who signs in without any other service. */
@LocalSignInTest
@TestPropertySource(
    properties = {
      "mentora.first-administrator.username=adminmentorapredict",
      "mentora.first-administrator.password=temporal de instalacion",
      "mentora.sign-in.administrator-password=true"
    })
class FirstAdministratorIT {
  @Autowired private SessionHttp http;
  @Autowired private LocalPeople people;

  @Test
  void theFirstAdministratorChangesThePasswordAndGetsATokenWithTheRole() {
    UUID method = people.localMethod(true);

    assertThat(attempt(method, null).getStatus()).isEqualTo(403);
    MockHttpServletResponse session = attempt(method, CHOSEN);

    assertThat(session.getStatus()).isEqualTo(200);
    assertThat(SessionHttp.claims(SessionHttp.field(session, "accessToken")))
        .contains("\"ADM\"", "\"idp\":\"propio\"");
  }

  private MockHttpServletResponse attempt(UUID method, @Nullable String chosen) {
    return http.signIn(
        method, credentials("adminmentorapredict", "temporal de instalacion", "MOBILE", chosen));
  }
}
