package ec.edu.mentora.tenant.interfaces;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.platform.permission.PermissionEvaluator;
import ec.edu.mentora.tenant.FakeInstitutionStore;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** A denial of identity-service closes a route that the role would open. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestInstitution.class)
class DeniedPermissionTest {

  @Autowired private MockMvc mvc;
  @Autowired private FakeInstitutionStore store;
  @MockitoBean private PermissionEvaluator permissions;

  @BeforeEach
  void resetInstitution() {
    store.install(TestInstitution.initial(), ModuleCatalogue.initial());
  }

  private static RequestPostProcessor administrator() {
    return jwt()
        .jwt(
            token ->
                token
                    .subject("0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11")
                    .claim("tid", TestInstitution.ID.toString()))
        .authorities(
            new SimpleGrantedAuthority("INSTITUTION_MEMBER"),
            new SimpleGrantedAuthority("ROLE_ADM"));
  }

  @ParameterizedTest
  @CsvSource({
    "GET,/v1/institution,ten.institution.read",
    "PATCH,/v1/institution,ten.institution.update",
    "GET,/v1/module-settings,ten.module.read",
    "PUT,/v1/modules/MOD-09,ten.institution.update",
    "PUT,/v1/parameters/any,ten.institution.update",
    "GET,/v1/parameters/any/history,ten.institution.read",
    "POST,/v1/parameters/any/versions/1/archive,ten.institution.update"
  })
  void aDenialClosesTheRoute(String method, String path, String permission) throws Exception {
    when(permissions.denies(permission)).thenReturn(true);

    mvc.perform(request(HttpMethod.valueOf(method), path).with(administrator()))
        .andExpect(status().isForbidden());

    verify(permissions).denies(permission);
  }

  @Test
  void withoutADenialTheRouteStaysOpen() throws Exception {
    mvc.perform(get("/v1/institution").with(administrator())).andExpect(status().isOk());
  }

  @Test
  void whatAnyMemberReadsAsksForNoPermission() throws Exception {
    mvc.perform(get("/v1/parameters").with(administrator())).andExpect(status().isOk());
    mvc.perform(get("/v1/modules").with(administrator())).andExpect(status().isOk());

    verifyNoInteractions(permissions);
  }
}
