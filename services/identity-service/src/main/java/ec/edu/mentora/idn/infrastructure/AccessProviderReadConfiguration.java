package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.ListLoginMethods;
import ec.edu.mentora.idn.application.ReadAccessProviders;
import ec.edu.mentora.idn.application.port.in.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.AccessProviderStore;
import ec.edu.mentora.idn.application.port.out.ProviderAvailabilityPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that read the access providers. */
@Configuration(proxyBeanMethods = false)
class AccessProviderReadConfiguration {

  @Bean
  ReadAccessProvidersUseCase readAccessProvidersUseCase(
      AccessProviderStore store, ProviderAvailabilityPort availability) {
    return new ReadAccessProviders(store, availability);
  }

  @Bean
  ListLoginMethodsUseCase listLoginMethodsUseCase(ReadAccessProvidersUseCase providers) {
    return new ListLoginMethods(providers);
  }
}
