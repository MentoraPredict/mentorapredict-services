package ec.edu.mentora.peo;

import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.id.UuidV7Generator;
import ec.edu.mentora.peo.application.RegistrarPersonaService;
import ec.edu.mentora.peo.application.port.out.PersonaRepositoryPort;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ConfiguracionBeans {
  @Bean
  Clock reloj() {
    return Clock.systemUTC();
  }

  @Bean
  IdGenerator idGenerator(Clock reloj) {
    return new UuidV7Generator(reloj);
  }

  @Bean
  RegistrarPersonaService registrarPersona(PersonaRepositoryPort personas, IdGenerator ids) {
    return new RegistrarPersonaService(personas, ids);
  }
}
