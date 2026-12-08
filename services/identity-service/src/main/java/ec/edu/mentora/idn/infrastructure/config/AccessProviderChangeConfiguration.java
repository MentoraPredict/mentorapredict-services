package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.access.AddAccessProvider;
import ec.edu.mentora.idn.application.access.ConfigureAccessProviders;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that change the access providers. */
@Configuration(proxyBeanMethods = false)
class AccessProviderChangeConfiguration {

  @Bean
  AddAccessProviderUseCase addAccessProviderUseCase(
      AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    return new AddAccessProvider(store, availability);
  }

  @Bean
  ConfigureAccessProvidersUseCase configureAccessProvidersUseCase(
      AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    return new ConfigureAccessProviders(store, availability);
  }
}
