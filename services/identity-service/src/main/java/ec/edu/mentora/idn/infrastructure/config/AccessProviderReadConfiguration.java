package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.access.ListLoginMethods;
import ec.edu.mentora.idn.application.access.ReadAccessProviders;
import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that read the access providers. */
@Configuration(proxyBeanMethods = false)
class AccessProviderReadConfiguration {

  @Bean
  ReadAccessProvidersUseCase readAccessProvidersUseCase(
      AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    return new ReadAccessProviders(store, availability);
  }

  @Bean
  ListLoginMethodsUseCase listLoginMethodsUseCase(ReadAccessProvidersUseCase providers) {
    return new ListLoginMethods(providers);
  }
}
