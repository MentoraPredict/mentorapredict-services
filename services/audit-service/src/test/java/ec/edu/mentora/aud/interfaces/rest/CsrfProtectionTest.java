package ec.edu.mentora.aud.interfaces.rest;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * A change is only accepted with a proof that no other site made the browser send it. The {@code
 * jwt()} of the tests skips that protection, so it is not used here.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CsrfProtectionTest {
  private static final String ROUTE = "/v1/integrity-verifications";

  @Autowired private MockMvc mvc;
  @MockitoBean private IntegrityUseCase integrity;
  @MockitoBean private JwtDecoder decoder;

  @Test
  void anIdentityTheBrowserKeepsIsNotEnoughToChangeSomething() throws Exception {
    mvc.perform(
            post(ROUTE)
                .with(user("admin").roles("ADM"))
                .cookie(new Cookie("session", "kept-by-the-browser")))
        .andExpect(status().isUnauthorized());
    mvc.perform(post(ROUTE).header("Authorization", "Basic dXNlcjpwYXNz"))
        .andExpect(status().isUnauthorized());
    verifyNoInteractions(integrity);
  }

  @Test
  void aBearerTokenNeedsNoOtherProof() throws Exception {
    when(decoder.decode("token"))
        .thenReturn(
            Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("tid", UUID.randomUUID().toString())
                .claim("roles", java.util.List.of("ADM"))
                .build());
    when(integrity.verify(null))
        .thenReturn(new IntegrityVerification(true, 1, 5, 1, null, null, null));

    mvc.perform(post(ROUTE).header("Authorization", "Bearer token")).andExpect(status().isOk());

    verify(integrity).verify(null);
  }
}
