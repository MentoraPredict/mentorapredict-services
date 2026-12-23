package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** A request with the refresh cookie changes nothing without the header of the web. */
@ConfiguredApiTest
class RefreshCookieCsrfTest {
  private static final Cookie COOKIE = new Cookie("mentora_refresh", "opaque");

  @Autowired private MockMvc mvc;
  @MockitoBean private SessionUseCase sessions;

  @ParameterizedTest
  @ValueSource(strings = {"/v1/sessions/renewal", "/v1/sessions/closure"})
  void theCookieAloneOrWithAFalseProofIsRefused(String route) throws Exception {
    assertThat(status(post(route).cookie(COOKIE))).isEqualTo(400);
    assertThat(status(post(route).cookie(COOKIE).header("X-Mentora-CSRF", "other"))).isEqualTo(400);
    // A form of another site can send a parameter, never a header.
    assertThat(status(post(route).cookie(COOKIE).param("_csrf", "1"))).isEqualTo(400);
    verifyNoInteractions(sessions);
  }

  @Test
  void theWebRenewsWithItsHeader() throws Exception {
    when(sessions.renew(TestInstallation.INSTITUTION, "opaque", SessionClient.WEB))
        .thenReturn(SessionResult.rejected());

    assertThat(status(post("/v1/sessions/renewal").cookie(COOKIE).header("X-Mentora-CSRF", "1")))
        .isEqualTo(401);

    verify(sessions).renew(TestInstallation.INSTITUTION, "opaque", SessionClient.WEB);
  }

  @Test
  void theMobileSendsItsTokenInTheBodyWithoutAnyHeader() throws Exception {
    assertThat(
            status(
                post("/v1/sessions/closure")
                    .contentType("application/json")
                    .content("{\"refreshToken\":\"opaque\"}")))
        .isEqualTo(204);

    verify(sessions).close(TestInstallation.INSTITUTION, "opaque");
  }

  private int status(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn().getResponse().getStatus();
  }
}
