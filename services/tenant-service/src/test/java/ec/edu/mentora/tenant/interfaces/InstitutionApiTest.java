package ec.edu.mentora.tenant.interfaces;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.tenant.FakeInstitutionStore;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.time.Instant;
import java.util.List;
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
  void theRequestThatCompletesTheDataRegistersTheInstitution() throws Exception {
    mvc.perform(get("/v1/institution").with(administrator()))
        .andExpect(jsonPath("$.registeredAt").doesNotExist());

    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"amie\":\"17H00001\",\"regime\":\"SIERRA_AMAZONIA\","
                        + "\"district\":\"D17D01\",\"area\":\"URBANA\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.registeredAt").exists());

    mvc.perform(get("/v1/institution").with(administrator()))
        .andExpect(jsonPath("$.registeredAt").exists());
    org.assertj.core.api.Assertions.assertThat(store.registered()).hasSize(1);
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

  @Test
  void theModelAndTheOfferAreCorrectedAndRead() throws Exception {
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"educationModel\":\"INTERCULTURAL_BILINGUE\",\"offerType\":\"EXTRAORDINARIA\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.educationModel").value("INTERCULTURAL_BILINGUE"))
        .andExpect(jsonPath("$.offerType").value("EXTRAORDINARIA"));
    mvc.perform(get("/v1/institution").with(administrator()))
        .andExpect(jsonPath("$.educationModel").value("INTERCULTURAL_BILINGUE"));
  }

  @Test
  void anUnknownModelIsABadRequest() throws Exception {
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"educationModel\":\"OTHER\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void anOrdinaryPublicClassificationWhilePeriodsAreNotThreeAnswers409() throws Exception {
    store.setPeriods(
        new ParameterHistory(
            ParameterCode.GRADING_PERIODS,
            List.of(
                new ParameterVersion(
                    ParameterCode.GRADING_PERIODS,
                    new GradingPeriods(4, PeriodType.OTRO),
                    ParameterCatalogue.ORIGIN,
                    null,
                    Instant.EPOCH,
                    null))));

    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"funding\":\"PARTICULAR\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"funding\":\"FISCAL\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CLASSIFICATION_CONFLICTS_WITH_PERIODS"));
  }
}
