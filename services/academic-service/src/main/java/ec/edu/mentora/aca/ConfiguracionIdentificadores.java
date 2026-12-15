package ec.edu.mentora.aca;

import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.id.UuidV7Generator;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ConfiguracionIdentificadores {
  @Bean
  Clock relojSistema() {
    return Clock.systemUTC();
  }

  @Bean
  IdGenerator generadorIds(Clock relojSistema) {
    return new UuidV7Generator(relojSistema);
  }
}
