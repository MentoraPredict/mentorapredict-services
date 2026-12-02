package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.ConfigureAccessMethods;
import ec.edu.mentora.idn.application.ListLoginMethods;
import ec.edu.mentora.idn.application.ReadAccessMethods;
import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.out.AccessMethodAvailabilityPort;
import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the access method use cases. */
@Configuration(proxyBeanMethods = false)
class AccessMethodsConfiguration {

  @Bean
  ReadAccessMethodsUseCase readAccessMethodsUseCase(
      AccessMethodStore store, AccessMethodAvailabilityPort availability) {
    return new ReadAccessMethods(store, availability);
  }

  @Bean
  ListLoginMethodsUseCase listLoginMethodsUseCase(ReadAccessMethodsUseCase methods) {
    return new ListLoginMethods(methods);
  }

  @Bean
  ConfigureAccessMethodsUseCase configureAccessMethodsUseCase(
      AccessMethodStore store, AccessMethodAvailabilityPort availability) {
    return new ConfigureAccessMethods(store, availability);
  }
}
