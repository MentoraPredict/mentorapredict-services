package ec.edu.mentora.peo;

import ec.edu.mentora.peo.application.port.in.PersonasUseCase;
import ec.edu.mentora.peo.interfaces.ManejadorErroresPeo;
import ec.edu.mentora.peo.interfaces.SeguridadPeoConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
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
      "peo.events.relay-enabled=false"
    })
@AutoConfigureMockMvc
@Import({SeguridadPeoConfig.class, ManejadorErroresPeo.class})
abstract class ContextoPersonasApi {
  @Autowired private MockMvc mvc;
  @MockitoBean private PersonasUseCase gestion;
  @MockitoBean private JdbcTemplate jdbc;

  MockMvc mvc() {
    return mvc;
  }

  PersonasUseCase gestion() {
    return gestion;
  }

  JdbcTemplate jdbc() {
    return jdbc;
  }
}
