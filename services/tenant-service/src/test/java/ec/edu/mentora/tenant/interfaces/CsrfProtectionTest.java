package ec.edu.mentora.tenant.interfaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.tenant.FakeInstitutionStore;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
@Import(TestInstitution.class)
class CsrfProtectionTest {
  private static final String ROUTE = "/v1/modules/MOD-05";
  private static final String BODY = "{\"enabled\":true}";

  @Autowired private MockMvc mvc;
  @Autowired private FakeInstitutionStore store;
  @MockitoBean private JwtDecoder decoder;

  @BeforeEach
  void resetInstitution() {
    store.install(TestInstitution.initial(), ModuleCatalogue.initial());
  }

  @Test
  void anIdentityTheBrowserKeepsIsNotEnoughToChangeSomething() throws Exception {
    int before = store.switched().size();

    mvc.perform(
            put(ROUTE)
                .with(user("admin").roles("ADM"))
                .cookie(new Cookie("session", "kept-by-the-browser"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
        .andExpect(status().isUnauthorized());

    assertThat(store.switched()).hasSize(before);
  }

  @Test
  void aBearerTokenNeedsNoOtherProof() throws Exception {
    when(decoder.decode("token"))
        .thenReturn(
            Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11")
                .claim("tid", TestInstitution.ID.toString())
                .claim("roles", List.of("ADM"))
                .build());

    mvc.perform(
            put(ROUTE)
                .header("Authorization", "Bearer token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
        .andExpect(status().isOk());
  }
}
