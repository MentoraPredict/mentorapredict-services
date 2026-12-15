package ec.edu.mentora.peo;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "DB_URL=jdbc:postgresql://localhost:5434/people",
      "DB_USER=peo_app",
      "DB_PASSWORD=peo_app",
      "DB_MIGRATION_USER=peo_migrator",
      "DB_MIGRATION_PASSWORD=peo_migrator",
      "spring.flyway.enabled=false",
      "peo.events.relay-enabled=false",
      "peo.academia.rest.enabled=true"
    })
@AutoConfigureMockMvc
class AcademicoSeguridadTest {
  @Autowired private MockMvc mvc;
  @MockitoBean private AcademiaPort academia;
  @MockitoBean private org.springframework.jdbc.core.JdbcTemplate jdbc;

  @Test
  void evenExistingPersonAdminRoleCannotCallAcademicPort() throws Exception {
    mvc.perform(
            get("/v1/academico/periodos")
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_ADM"))
                        .jwt(t -> t.claim("tid", UUID.randomUUID().toString()))))
        .andExpect(status().isForbidden());
    verifyNoInteractions(academia);
    org.assertj.core.api.Assertions.assertThat(jdbc).isNotNull();
  }
}
