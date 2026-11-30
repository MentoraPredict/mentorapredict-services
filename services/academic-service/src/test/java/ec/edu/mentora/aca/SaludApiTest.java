package ec.edu.mentora.aca;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Health and management endpoint exposure checks. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SaludApiTest {
  @Autowired private MockMvc mvc;

  @Test
  void sondasRespondenSinDetallesYActuatorSoloExponeHealthEInfo() throws Exception {
    for (String ruta :
        new String[] {
          "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"
        }) {
      mvc.perform(get(ruta))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("UP"))
          .andExpect(jsonPath("$.components").doesNotExist())
          .andExpect(jsonPath("$.details").doesNotExist());
    }

    mvc.perform(get("/actuator/info")).andExpect(status().isOk());
    for (String endpoint :
        new String[] {"env", "beans", "configprops", "heapdump", "loggers", "metrics"}) {
      mvc.perform(get("/actuator/" + endpoint)).andExpect(status().isNotFound());
    }
  }
}
