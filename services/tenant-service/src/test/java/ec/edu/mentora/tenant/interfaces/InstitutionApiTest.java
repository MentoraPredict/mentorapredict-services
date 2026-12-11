package ec.edu.mentora.tenant.interfaces;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.tenant.FakeInstitutionStore;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The routes of the institution with the security filters, without a database. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestInstitution.class)
class InstitutionApiTest {
  private static final String TID = TestInstitution.ID.toString();

  @Autowired private MockMvc mvc;
  @Autowired private FakeInstitutionStore store;

  /** The context is shared, so each test starts from the institution without corrections. */
  @BeforeEach
  void resetInstitution() {
    store.install(TestInstitution.initial(), ModuleCatalogue.initial());
  }

  private static RequestPostProcessor administrator() {
    return jwt()
        .jwt(token -> token.subject("0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11").claim("tid", TID))
        .authorities(new SimpleGrantedAuthority("ROLE_ADM"));
  }

  @Test
  void anAdministratorReadsTheInstitution() throws Exception {
    mvc.perform(get("/v1/institution").with(administrator()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(TID))
        .andExpect(jsonPath("$.name").value("Colegio de prueba"))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.amie").doesNotExist());
  }

  @Test
  void anAdministratorCorrectsTheInstitution() throws Exception {
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amie\":\"17H00001\",\"funding\":\"PARTICULAR\",\"area\":\"URBANA\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.amie").value("17H00001"))
        .andExpect(jsonPath("$.funding").value("PARTICULAR"))
        .andExpect(jsonPath("$.area").value("URBANA"));
  }

  @Test
  void aBlankNameOrAnUnknownFundingIsABadRequest() throws Exception {
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"funding\":\"OTHER\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void withoutTokenTheAnswerIs401() throws Exception {
    mvc.perform(get("/v1/institution")).andExpect(status().isUnauthorized());
  }

  @Test
  void aTokenWithoutTheAdministratorRoleIs403() throws Exception {
    mvc.perform(
            get("/v1/institution")
                .with(
                    jwt()
                        .jwt(token -> token.claim("tid", TID))
                        .authorities(new SimpleGrantedAuthority("ROLE_TCH"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void aRouteWithoutARuleIsDenied() throws Exception {
    mvc.perform(get("/v1/modules").with(administrator())).andExpect(status().isForbidden());
  }
}
