package ec.edu.mentora.tenant.interfaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.tenant.FakeInstitutionStore;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The routes of the modules with the security filters, without a database. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestInstitution.class)
class ModuleApiTest {
  private static final String TID = TestInstitution.ID.toString();
  private static final String ADMINISTRATOR = "0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11";
  private static final String MEMBER = "INSTITUTION_MEMBER";

  @Autowired private MockMvc mvc;
  @Autowired private FakeInstitutionStore store;

  /** The context is shared with other tests, so each one starts from the same institution. */
  @BeforeEach
  void resetInstitution() {
    store.install(TestInstitution.initial(), ModuleCatalogue.initial());
  }

  private static RequestPostProcessor administrator() {
    return jwt()
        .jwt(token -> token.subject(ADMINISTRATOR).claim("tid", TID))
        .authorities(new SimpleGrantedAuthority(MEMBER), new SimpleGrantedAuthority("ROLE_ADM"));
  }

  private static RequestPostProcessor teacher() {
    return jwt()
        .jwt(token -> token.subject(ADMINISTRATOR).claim("tid", TID))
        .authorities(new SimpleGrantedAuthority(MEMBER), new SimpleGrantedAuthority("ROLE_DOC"));
  }

  private static RequestPostProcessor ofAnotherInstitution() {
    return jwt()
        .jwt(token -> token.subject(ADMINISTRATOR).claim("tid", UUID.randomUUID().toString()));
  }

  private ResultActions switchModule(String code, String body, RequestPostProcessor user)
      throws Exception {
    return mvc.perform(
        put("/v1/modules/" + code)
            .with(user)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  void anyUserOfTheInstitutionSeesTheNameAndTheModulesThatAreOn() throws Exception {
    mvc.perform(get("/v1/modules").with(teacher()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.institutionName").value("Colegio de prueba"))
        .andExpect(jsonPath("$.activeModules[0]").value("MOD-01"))
        .andExpect(jsonPath("$.activeModules[?(@ == 'MOD-09')]").isEmpty());
  }

  @Test
  void theActiveModulesNeedAValidTokenOfThisInstitution() throws Exception {
    mvc.perform(get("/v1/modules")).andExpect(status().isUnauthorized());
    mvc.perform(get("/v1/modules").with(ofAnotherInstitution())).andExpect(status().isForbidden());
  }

  @Test
  void anAdministratorSeesEveryModuleWithItsRules() throws Exception {
    mvc.perform(get("/v1/module-settings").with(administrator()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.modules.length()").value(12))
        .andExpect(jsonPath("$.modules[0].code").value("MOD-01"))
        .andExpect(jsonPath("$.modules[0].mandatory").value(true))
        .andExpect(jsonPath("$.modules[0].requires").isEmpty())
        .andExpect(jsonPath("$.modules[6].code").value("MOD-07"))
        .andExpect(jsonPath("$.modules[6].requires[0]").value("MOD-04"))
        .andExpect(jsonPath("$.modules[4].mandatory").value(false))
        .andExpect(jsonPath("$.modules[8].enabled").value(false));
  }

  @Test
  void theSettingsAreOnlyForAnAdministrator() throws Exception {
    mvc.perform(get("/v1/module-settings").with(teacher())).andExpect(status().isForbidden());
    mvc.perform(get("/v1/module-settings")).andExpect(status().isUnauthorized());
  }

  @Test
  void anAdministratorTurnsAModuleOffAndTheChangeIsRecorded() throws Exception {
    switchModule("MOD-05", "{\"enabled\":false}", administrator())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("MOD-05"))
        .andExpect(jsonPath("$.enabled").value(false))
        .andExpect(jsonPath("$.contracted").value(true));

    assertThat(store.history()).hasSize(1);
    assertThat(store.history().getFirst().authorId()).hasToString(ADMINISTRATOR);
    assertThat(store.switched()).hasSize(1);
    mvc.perform(get("/v1/modules").with(teacher()))
        .andExpect(jsonPath("$.activeModules[?(@ == 'MOD-05')]").isEmpty());
  }

  @Test
  void aMandatoryModuleCannotBeTurnedOff() throws Exception {
    switchModule("MOD-01", "{\"enabled\":false}", administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("MANDATORY_MODULE"));

    assertThat(store.switched()).isEmpty();
  }

  @Test
  void pensionsNeedARegisteredFundingThatChargesThem() throws Exception {
    switchModule("MOD-09", "{\"enabled\":true}", administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("NOT_ALLOWED_FOR_FUNDING"));

    patchInstitution("{\"funding\":\"MUNICIPAL\"}");
    switchModule("MOD-09", "{\"enabled\":true}", administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("NOT_ALLOWED_FOR_FUNDING"));

    patchInstitution("{\"funding\":\"PARTICULAR\"}");
    switchModule("MOD-09", "{\"enabled\":true}", administrator())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(true));
  }

  @Test
  void aFundingThatForbidsAModuleThatIsOnAnswers409WithTheCodeAtTheTop() throws Exception {
    patchInstitution("{\"funding\":\"PARTICULAR\"}");
    switchModule("MOD-09", "{\"enabled\":true}", administrator()).andExpect(status().isOk());

    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"funding\":\"MUNICIPAL\"}"))
        .andExpect(status().isConflict())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("FUNDING_CONFLICTS_WITH_MODULE"))
        .andExpect(jsonPath("$.properties").doesNotExist());
  }

  @Test
  void aModuleThatIsMissingItsDependenciesNamesThem() throws Exception {
    store.setModules(
        ModuleCatalogue.initial().stream()
            .map(
                m ->
                    m.code().equals("MOD-07") || m.code().equals("MOD-04")
                        ? new InstitutionModule(m.code(), true, false)
                        : m)
            .toList());

    switchModule("MOD-07", "{\"enabled\":true}", administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("MISSING_DEPENDENCY"))
        .andExpect(jsonPath("$.modules[0]").value("MOD-04"));
  }

  @Test
  void aModuleThatWasNotContractedAnswers403() throws Exception {
    store.setModules(
        ModuleCatalogue.initial().stream()
            .map(m -> m.code().equals("MOD-05") ? new InstitutionModule("MOD-05", false, false) : m)
            .toList());

    switchModule("MOD-05", "{\"enabled\":true}", administrator())
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("NOT_CONTRACTED"));
  }

  @Test
  void anUnknownModuleAnswers404() throws Exception {
    switchModule("MOD-99", "{\"enabled\":true}", administrator()).andExpect(status().isNotFound());
  }

  @Test
  void aBodyWithoutTheStateIsABadRequest() throws Exception {
    switchModule("MOD-05", "{}", administrator()).andExpect(status().isBadRequest());
  }

  @Test
  void onlyAnAdministratorSwitchesModules() throws Exception {
    switchModule("MOD-05", "{\"enabled\":false}", teacher()).andExpect(status().isForbidden());
    mvc.perform(
            put("/v1/modules/MOD-05")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false}"))
        .andExpect(status().isUnauthorized());
    assertThat(store.switched()).isEmpty();
  }

  private void patchInstitution(String body) throws Exception {
    mvc.perform(
            patch("/v1/institution")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk());
  }
}
